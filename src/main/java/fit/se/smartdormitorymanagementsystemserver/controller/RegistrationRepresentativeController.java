package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationRepresentativeDtos.*;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos;
import fit.se.smartdormitorymanagementsystemserver.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/management/registrations/representatives")
public class RegistrationRepresentativeController {
  private final RegistrationService service;
  private final RoomUtilityService utilities;

  @ReadRateLimit(key = "registrationRepresentative.options")
  @PostMapping("/options")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xem')")
  public FilterOptions options() {
    return service.options();
  }

  @ReadRateLimit(key = "registrationRepresentative.search")
  @PostMapping("/search")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xem')")
  public PageResponse<Row> search(@Valid @RequestBody Search request) {
    return service.search(request);
  }

  @PostMapping("/assign")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('dang_ky.xu_ly')")
  public RoomUtilityDtos.Account assign(@Valid @RequestBody RoomUtilityDtos.Assignment request) {
    return utilities.assign(request);
  }
}
