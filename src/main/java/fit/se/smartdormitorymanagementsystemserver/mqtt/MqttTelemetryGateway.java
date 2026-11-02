package fit.se.smartdormitorymanagementsystemserver.mqtt;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.eclipse.paho.mqttv5.client.IMqttToken;
import org.eclipse.paho.mqttv5.client.MqttActionListener;
import org.eclipse.paho.mqttv5.client.MqttAsyncClient;
import org.eclipse.paho.mqttv5.client.MqttCallback;
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions;
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse;
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence;
import org.eclipse.paho.mqttv5.common.MqttException;
import org.eclipse.paho.mqttv5.common.MqttMessage;
import org.eclipse.paho.mqttv5.common.MqttSubscription;
import org.eclipse.paho.mqttv5.common.packet.MqttProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Kết nối Backend với Mosquitto: subscribe bản tin thiết bị (QoS 1, phiên bền) và publish ACK.
 *
 * <p>Phiên bền ({@code cleanStart=false} + client ID cố định): khi Backend khởi động lại, broker giữ các bản tin
 * QoS 1 đến trong lúc vắng mặt. Bản tin chỉ được xác nhận với broker (PUBACK thủ công) sau khi xử lý xong. Xử
 * lý chạy trên pool riêng, sự cố an toàn được ưu tiên trước số đo giờ.
 */
@Component
@ConditionalOnProperty(prefix = "app.mqtt", name = "enabled", havingValue = "true")
public class MqttTelemetryGateway implements SmartLifecycle, MqttCallback {
    private static final Logger LOGGER = LoggerFactory.getLogger(MqttTelemetryGateway.class);
    private static final int QOS_AT_LEAST_ONCE = 1;
    private static final long RETRY_SECONDS = 10;

    private final MqttBrokerProperties properties;
    private final MqttTelemetryHandler handler;
    private final AtomicLong arrivalOrder = new AtomicLong();
    private final ScheduledExecutorService reconnector = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "mqtt-reconnect");
        thread.setDaemon(true);
        return thread;
    });
    private ThreadPoolExecutor workers;
    private MqttAsyncClient client;
    private volatile boolean running;

    /** Tạo gateway; chưa kết nối cho tới khi Spring gọi {@link #start()}. */
    public MqttTelemetryGateway(MqttBrokerProperties properties, MqttTelemetryHandler handler) {
        this.properties = properties;
        this.handler = handler;
    }

    /** Một bản tin chờ xử lý; sắp theo độ ưu tiên loại bản tin rồi thứ tự đến. */
    private record Task(int priority, long order, Runnable work) implements Runnable, Comparable<Task> {
        /** Chạy phần xử lý của bản tin. */
        @Override
        public void run() {
            work.run();
        }

        /** Bản tin ưu tiên cao (số nhỏ) chạy trước; cùng ưu tiên thì theo thứ tự đến. */
        @Override
        public int compareTo(Task other) {
            int byPriority = Integer.compare(priority, other.priority);
            return byPriority != 0 ? byPriority : Long.compare(order, other.order);
        }
    }

    /** Khởi tạo pool xử lý và MQTT client (PUBACK thủ công) rồi bắt đầu kết nối broker không chặn khởi động. */
    @Override
    public void start() {
        try {
            workers = new ThreadPoolExecutor(properties.getWorkerThreads(), properties.getWorkerThreads(),
                    0L, TimeUnit.MILLISECONDS, new PriorityBlockingQueue<>());
            client = new MqttAsyncClient(properties.getUrl(), properties.getClientId(), new MemoryPersistence());
            client.setCallback(this);
            client.setManualAcks(true);
            running = true;
            connect();
        } catch (MqttException exception) {
            throw new IllegalStateException("Không khởi tạo được MQTT client", exception);
        }
    }

    /** Kết nối broker với phiên bền (cleanStart=false), tự kết nối lại; lỗi lần đầu thì hẹn thử lại. */
    private void connect() {
        if (!running || client.isConnected()) return;
        MqttConnectionOptions options = new MqttConnectionOptions();
        options.setCleanStart(false);
        options.setSessionExpiryInterval(properties.getSessionExpirySeconds());
        options.setKeepAliveInterval(properties.getKeepAliveSeconds());
        options.setAutomaticReconnect(true);
        options.setAutomaticReconnectDelay(1, 60);
        if (properties.getUsername() != null && !properties.getUsername().isBlank()) {
            options.setUserName(properties.getUsername());
        }
        if (properties.getPassword() != null && !properties.getPassword().isBlank()) {
            options.setPassword(properties.getPassword().getBytes(StandardCharsets.UTF_8));
        }
        try {
            client.connect(options, null, new MqttActionListener() {
                @Override
                public void onSuccess(IMqttToken token) {
                    LOGGER.info("Đã kết nối MQTT broker {}", properties.getUrl());
                }

                @Override
                public void onFailure(IMqttToken token, Throwable exception) {
                    // Paho chỉ tự kết nối lại sau lần kết nối đầu thành công; lần đầu lỗi phải tự thử lại.
                    LOGGER.warn("Chưa kết nối được MQTT broker: {}. Thử lại sau {} giây",
                            exception != null ? exception.getMessage() : "unknown", RETRY_SECONDS);
                    scheduleReconnect();
                }
            });
        } catch (MqttException exception) {
            LOGGER.warn("Kết nối MQTT lỗi: {}. Thử lại sau {} giây", exception.getMessage(), RETRY_SECONDS);
            scheduleReconnect();
        }
    }

    /** Hẹn thử kết nối lại sau {@value #RETRY_SECONDS} giây nếu gateway còn chạy. */
    private void scheduleReconnect() {
        if (running) reconnector.schedule(this::connect, RETRY_SECONDS, TimeUnit.SECONDS);
    }

    /** Sau mỗi lần kết nối (kể cả kết nối lại): subscribe topic bản tin và trạng thái thiết bị với QoS 1. */
    @Override
    public void connectComplete(boolean reconnect, String serverURI) {
        String prefix = properties.getTopicPrefix();
        try {
            client.subscribe(new MqttSubscription[] {
                    new MqttSubscription(MqttDeviceTopic.uplinkFilter(prefix), QOS_AT_LEAST_ONCE),
                    new MqttSubscription(MqttDeviceTopic.statusFilter(prefix), QOS_AT_LEAST_ONCE)
            });
            LOGGER.info("Đã subscribe topic thiết bị {} ({})", prefix, reconnect ? "kết nối lại" : "kết nối mới");
        } catch (MqttException exception) {
            LOGGER.error("Subscribe topic MQTT lỗi: {}", exception.getMessage());
        }
    }

    /** Nhận bản tin từ broker: đưa vào pool theo độ ưu tiên; PUBACK chỉ gửi sau khi xử lý xong. */
    @Override
    public void messageArrived(String topic, MqttMessage message) {
        var parsed = MqttDeviceTopic.parse(properties.getTopicPrefix(), topic);
        if (parsed.isEmpty()) {
            complete(message);
            return;
        }
        MqttDeviceTopic deviceTopic = parsed.get();
        int priority = deviceTopic.isStatus() ? 1 : deviceTopic.kind().priority();
        byte[] payload = message.getPayload();
        workers.execute(new Task(priority, arrivalOrder.incrementAndGet(), () -> {
            try {
                handler.handle(deviceTopic, payload).ifPresent(ack -> publish(ack.topic(), ack.payload()));
            } catch (Exception exception) {
                LOGGER.error("Lỗi xử lý bản tin MQTT {}: {}", topic, exception.getMessage(), exception);
            } finally {
                complete(message);
            }
        }));
    }

    /** Gửi PUBACK cho bản tin QoS 1 để broker xóa khỏi phiên của Backend. */
    private void complete(MqttMessage message) {
        try {
            if (message.getQos() > 0) client.messageArrivedComplete(message.getId(), message.getQos());
        } catch (MqttException exception) {
            LOGGER.warn("Không gửi được PUBACK cho bản tin {}: {}", message.getId(), exception.getMessage());
        }
    }

    /** Gửi ACK ứng dụng (QoS 1, không giữ lại) cho thiết bị; lỗi chỉ ghi log vì thiết bị sẽ gửi lại. */
    private void publish(String topic, byte[] payload) {
        try {
            MqttMessage message = new MqttMessage(payload);
            message.setQos(QOS_AT_LEAST_ONCE);
            message.setRetained(false);
            client.publish(topic, message);
        } catch (MqttException exception) {
            // Thiết bị không nhận được ACK sẽ gửi lại; lần sau nhận ACK DUPLICATE.
            LOGGER.warn("Không publish được ACK tới {}: {}", topic, exception.getMessage());
        }
    }

    /** Backend đang kết nối broker hay không. */
    public boolean isConnected() {
        return client != null && client.isConnected();
    }

    /** Ghi log khi mất kết nối; Paho tự kết nối lại. */
    @Override
    public void disconnected(MqttDisconnectResponse response) {
        LOGGER.warn("Mất kết nối MQTT broker: {}", response != null ? response.getReasonString() : "unknown");
    }

    /** Ghi log lỗi giao thức MQTT. */
    @Override
    public void mqttErrorOccurred(MqttException exception) {
        LOGGER.error("Lỗi MQTT: {}", exception.getMessage());
    }

    /** ACK đã tới broker; không cần xử lý thêm. */
    @Override
    public void deliveryComplete(IMqttToken token) {
        // ACK QoS 1 đã tới broker; không cần xử lý thêm.
    }

    /** Không dùng xác thực mở rộng (gói AUTH) của MQTT 5. */
    @Override
    public void authPacketArrived(int reasonCode, MqttProperties mqttProperties) {
        // Không dùng xác thực mở rộng (AUTH packet) của MQTT 5.
    }

    /** Dừng nhận bản tin: chờ pool xử lý xong (tối đa 10 giây) rồi ngắt kết nối broker. */
    @Override
    public void stop() {
        running = false;
        reconnector.shutdownNow();
        if (workers != null) {
            workers.shutdown();
            try {
                workers.awaitTermination(10, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
        try {
            if (client != null && client.isConnected()) client.disconnect().waitForCompletion(5000);
            if (client != null) client.close();
        } catch (MqttException exception) {
            LOGGER.warn("Đóng kết nối MQTT lỗi: {}", exception.getMessage());
        }
    }

    /** Gateway đã được khởi động và chưa dừng. */
    @Override
    public boolean isRunning() {
        return running;
    }
}
