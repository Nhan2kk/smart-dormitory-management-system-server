package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentQrResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.PaymentStatusResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskCampaign;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRegistrationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRoomOptions;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRoomSearch;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.service.DeskRegistrationService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.RegistrationPaymentService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API nhân viên đăng ký hộ sinh viên khi đợt đã đóng: tìm giường trống, tạo đơn, thu tiền qua QR. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/management/registrations/desk")
@PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('dang_ky.dang_ky_ho'))")
public class DeskRegistrationController {
    private final DeskRegistrationService service;
    private final RegistrationPaymentService paymentService;

    /** Đợt đã đóng còn đăng ký hộ được. */
    @PostMapping("/campaigns")
    public List<DeskCampaign> campaigns() {
        return service.campaigns();
    }

    /** Sinh viên theo mã và các phòng còn giường trống cho sinh viên đó. */
    @PostMapping("/rooms")
    public DeskRoomOptions rooms(@Valid @RequestBody DeskRoomSearch request) {
        return service.findRooms(request);
    }

    /** Tạo đơn đăng ký cho sinh viên. */
    @PostMapping
    public RegistrationResponse register(@Valid @RequestBody DeskRegistrationRequest request) {
        return service.register(request);
    }

    /** Mã QR để sinh viên thanh toán tại quầy. */
    @PostMapping("/{id}/payment-init")
    public PaymentQrResponse initPayment(@PathVariable String id) {
        return paymentService.initPaymentAtDesk(id);
    }

    /** Trạng thái thanh toán của đơn. */
    @PostMapping("/{id}/payment-status")
    public PaymentStatusResponse paymentStatus(@PathVariable String id) {
        return paymentService.getStatusAtDesk(id);
    }
}
