package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

/** Gửi email mã xác nhận đặt lại mật khẩu. */
@Service
public class PasswordResetCodeSender {
    private static final Logger LOGGER = LoggerFactory.getLogger(PasswordResetCodeSender.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailFrom;

    /** Tạo bộ gửi email dùng JavaMailSender và địa chỉ gửi cấu hình. */
    public PasswordResetCodeSender(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${app.password-reset.email.from:}") String mailFrom) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailFrom = mailFrom;
    }

    /** Gửi mã xác nhận (bản text và HTML); chưa cấu hình mail hoặc gửi lỗi thì 503. */
    public void send(User user, String email, String otp, long expiryMinutes) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || !StringUtils.hasText(mailFrom)) {
            throw deliveryUnavailable("Chưa cấu hình máy chủ gửi email");
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(mailFrom);
            helper.setTo(email);
            helper.setSubject("Mã xác thực đặt lại mật khẩu SDMS");
            helper.setText(createPlainText(user.getFullName(), otp, expiryMinutes),
                    createHtml(user.getFullName(), otp, expiryMinutes));
            mailSender.send(message);
        } catch (MessagingException | RuntimeException exception) {
            LOGGER.error(
                    "Password reset email delivery failed via SMTP (type={}): {}",
                    exception.getClass().getSimpleName(),
                    exception.getMessage(),
                    exception);
            throw deliveryUnavailable("Không thể gửi mã xác thực qua email");
        }
    }

    /** Nội dung email dạng văn bản. */
    private String createPlainText(String fullName, String otp, long expiryMinutes) {
        return "Xin chào " + fullName + ",\n\n"
                + "Bạn vừa yêu cầu đặt lại mật khẩu cho tài khoản SDMS.\n"
                + "Mã xác thực của bạn là: " + otp + "\n"
                + "Mã có hiệu lực trong " + expiryMinutes + " phút.\n\n"
                + "Không chia sẻ mã này với bất kỳ ai. Nếu bạn không thực hiện yêu cầu, hãy bỏ qua email này.\n\n"
                + "Hệ thống Quản lý Ký túc xá SDMS";
    }

    /** Nội dung email dạng HTML (đã escape dữ liệu). */
    private String createHtml(String fullName, String otp, long expiryMinutes) {
        String safeName = HtmlUtils.htmlEscape(fullName, StandardCharsets.UTF_8.name());
        String safeOtp = HtmlUtils.htmlEscape(otp, StandardCharsets.UTF_8.name());
        return """
                <!doctype html>
                <html lang="vi">
                  <body style="margin:0;padding:0;background:#f3f6fa;font-family:Arial,Helvetica,sans-serif;color:#1f2937;">
                    <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background:#f3f6fa;padding:32px 12px;">
                      <tr>
                        <td align="center">
                          <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:560px;background:#ffffff;border:1px solid #dbe4ee;border-radius:20px;overflow:hidden;box-shadow:0 12px 32px rgba(15,70,103,.10);">
                            <tr>
                              <td style="background:#0f4667;padding:28px 32px;text-align:center;">
                                <div style="display:inline-block;width:52px;height:52px;line-height:52px;border-radius:16px;background:#ffffff;color:#0f4667;font-size:20px;font-weight:800;">SD</div>
                                <div style="margin-top:14px;color:#ffffff;font-size:20px;font-weight:700;">Hệ thống Quản lý Ký túc xá</div>
                                <div style="margin-top:5px;color:#cde3ef;font-size:13px;">SMART DORMITORY MANAGEMENT SYSTEM</div>
                              </td>
                            </tr>
                            <tr>
                              <td style="padding:32px;">
                                <h1 style="margin:0;color:#102a43;font-size:23px;line-height:32px;">Xác thực đặt lại mật khẩu</h1>
                                <p style="margin:18px 0 0;font-size:15px;line-height:24px;">Xin chào <strong>%s</strong>,</p>
                                <p style="margin:10px 0 0;font-size:15px;line-height:24px;color:#526477;">Bạn vừa yêu cầu đặt lại mật khẩu cho tài khoản SDMS. Sử dụng mã xác thực dưới đây để tiếp tục:</p>
                                <div style="margin:26px 0;padding:22px;border:1px solid #b8d7e8;border-radius:16px;background:#edf7fc;text-align:center;">
                                  <div style="font-size:12px;font-weight:700;letter-spacing:1.5px;color:#52758a;text-transform:uppercase;">Mã xác thực</div>
                                  <div style="margin-top:9px;color:#0f4667;font-family:'Courier New',monospace;font-size:36px;font-weight:800;letter-spacing:9px;">%s</div>
                                  <div style="margin-top:10px;color:#64788a;font-size:13px;">Có hiệu lực trong <strong>%d phút</strong></div>
                                </div>
                                <div style="padding:14px 16px;border-left:4px solid #e5a430;border-radius:8px;background:#fff8e8;color:#70531c;font-size:13px;line-height:20px;">
                                  <strong>Lưu ý bảo mật:</strong> Không chia sẻ mã này với bất kỳ ai. Nhân viên SDMS sẽ không bao giờ yêu cầu bạn cung cấp mã xác thực.
                                </div>
                                <p style="margin:22px 0 0;color:#6b7c8d;font-size:13px;line-height:21px;">Nếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này. Mật khẩu hiện tại của bạn vẫn được giữ nguyên.</p>
                              </td>
                            </tr>
                            <tr>
                              <td style="border-top:1px solid #e6edf3;background:#f8fafc;padding:20px 32px;text-align:center;color:#7b8b99;font-size:12px;line-height:19px;">
                                Đây là email tự động từ SDMS, vui lòng không trả lời email này.<br>
                                © 2026 Smart Dormitory Management System
                              </td>
                            </tr>
                          </table>
                        </td>
                      </tr>
                    </table>
                  </body>
                </html>
                """.formatted(safeName, safeOtp, expiryMinutes);
    }

    /** Lỗi 503 khi không gửi được email. */
    private ApiException deliveryUnavailable(String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, message + ". Vui lòng thử lại sau.");
    }
}
