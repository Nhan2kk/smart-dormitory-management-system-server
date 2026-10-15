package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/management/utility-tariffs/billing-schedule")
@RequiredArgsConstructor
@PreAuthorize(
    "(hasRole('ADMIN') or hasRole('EMPLOYEE')) and (hasRole('ADMIN') or"
        + " hasAuthority('gia_dien_nuoc.quan_ly'))")
public class RoomUtilityScheduleController {
  private final RoomUtilityService service;

  @PostMapping("/search")
  public List<Schedule> search() {
    return service.schedules();
  }

  @PostMapping("/configure")
  public Schedule configure(@Valid @RequestBody ScheduleInput r) {
    return service.configure(r);
  }
}
