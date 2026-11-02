package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

/** Tạo đường dẫn ảnh QR VietQR cho chuyển khoản. */
@Component
public class VietQrUrlBuilder {
    private final SepayProperties properties;

    /** Tạo bộ dựng dùng thông tin tài khoản nhận trong cấu hình SePay. */
    public VietQrUrlBuilder(SepayProperties properties) {
        this.properties = properties;
    }

    /** Đường dẫn ảnh QR với tài khoản nhận, số tiền và nội dung là mã thanh toán. */
    public String build(long amount, String code) {
        return properties.getQrImageBaseUrl() + "?acc=" + enc(properties.getBankAccountNumber())
                + "&bank=" + enc(properties.getBankCode()) + "&amount=" + amount
                + "&des=" + enc(code) + "&template=compact&showinfo=true&holder=" + enc(properties.getAccountHolder());
    }

    /** Mã hóa giá trị cho tham số URL. */
    private String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
