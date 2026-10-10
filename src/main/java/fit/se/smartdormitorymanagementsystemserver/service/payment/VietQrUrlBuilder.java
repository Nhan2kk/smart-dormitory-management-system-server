package fit.se.smartdormitorymanagementsystemserver.service.payment;

import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;

@Component
public class VietQrUrlBuilder {
    private final SepayProperties properties;
    public VietQrUrlBuilder(SepayProperties properties) { this.properties = properties; }
    public String build(long amount, String code) {
        return properties.getQrImageBaseUrl() + "?acc=" + enc(properties.getBankAccountNumber())
                + "&bank=" + enc(properties.getBankCode()) + "&amount=" + amount
                + "&des=" + enc(code) + "&template=compact&showinfo=true&holder=" + enc(properties.getAccountHolder());
    }
    private String enc(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }
}
