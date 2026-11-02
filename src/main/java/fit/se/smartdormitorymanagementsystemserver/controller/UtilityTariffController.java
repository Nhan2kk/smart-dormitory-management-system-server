package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.UtilityTariffService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API biểu giá điện nước theo phiên bản (có hiệu lực theo thời gian). */
@RestController
@RequestMapping("/management/utility-tariffs")
public class UtilityTariffController {
    private final UtilityTariffService service;

    /** Tạo controller dùng service biểu giá. */
    public UtilityTariffController(UtilityTariffService service) {
        this.service = service;
    }

    /** Các phiên bản biểu giá điện/nước theo bộ lọc. */
    @ReadRateLimit(key = "utilityTariff.search")
    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('gia_dien_nuoc.xem')")
    public List<TariffDtos.Tariff> search(@RequestBody(required = false) TariffDtos.Search request) {
        return service.search(request);
    }

    /** Tạo phiên bản biểu giá mới (bậc giá, ngày hiệu lực). */
    @PostMapping("/create")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('gia_dien_nuoc.quan_ly')")
    public TariffDtos.Tariff create(@RequestBody TariffDtos.Create request) {
        return service.create(request);
    }

    /** Tính thử tiền cho một sản lượng theo biểu giá. */
    @PostMapping("/preview")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('gia_dien_nuoc.xem')")
    public TariffDtos.Calculation preview(@RequestBody TariffDtos.Preview request) {
        return service.preview(request);
    }
}
