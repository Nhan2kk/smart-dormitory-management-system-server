package fit.se.smartdormitorymanagementsystemserver.service.chat;

import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.*;

/** Multiple tabs/devices are tracked individually; disconnecting one does not mark all offline. */
@Component
public class ChatPresenceTracker {
    private final ConcurrentHashMap<String,String> sessions=new ConcurrentHashMap<>();
    @EventListener public void connected(SessionConnectedEvent event) {
        var h=StompHeaderAccessor.wrap(event.getMessage());
        if(event.getUser()!=null && h.getSessionId()!=null) sessions.put(h.getSessionId(),event.getUser().getName());
    }
    @EventListener public void disconnected(SessionDisconnectEvent event) { sessions.remove(event.getSessionId()); }
    public boolean online(String username) { return sessions.containsValue(username); }
}
