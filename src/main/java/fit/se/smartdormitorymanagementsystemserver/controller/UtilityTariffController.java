package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos;
import fit.se.smartdormitorymanagementsystemserver.service.UtilityTariffService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/utility-tariffs")
public class UtilityTariffController {
    private final UtilityTariffService service;
    public UtilityTariffController(UtilityTariffService service) { this.service = service; }

    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('gia_dien_nuoc.xem')")
    public List<TariffDtos.Tariff> search(@RequestBody(required = false) TariffDtos.Search request) { return service.search(request); }

    @PostMapping("/create")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('gia_dien_nuoc.quan_ly')")
    public TariffDtos.Tariff create(@RequestBody TariffDtos.Create request) { return service.create(request); }

    @PostMapping("/update")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('gia_dien_nuoc.quan_ly')")
    public TariffDtos.Tariff update(@RequestBody TariffDtos.Update request) { return service.update(request); }

    @PostMapping("/preview")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('gia_dien_nuoc.xem')")
    public TariffDtos.Calculation preview(@RequestBody TariffDtos.Preview request) { return service.preview(request); }

    @PostMapping("/activate")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('gia_dien_nuoc.quan_ly')")
    public TariffDtos.Tariff activate(@RequestBody TariffDtos.Activate request) { return service.activate(request); }
}
