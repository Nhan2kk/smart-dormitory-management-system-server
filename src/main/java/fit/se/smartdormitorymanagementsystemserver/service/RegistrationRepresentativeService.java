package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationRepresentativeDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RegistrationRepresentativeService {
  private final RegistrationRepository registrations;
  private final RegistrationCampaignRepository campaigns;
  private final RoomRepository rooms;
  private final StudentRepository students;
  private final UserRepository users;
  private final BedRepository beds;
  private final RoomUtilityAccountRepository accounts;
  private final CurrentUserService current;

  @Transactional(readOnly = true)
  public PageResponse<Row> search(Search request) {
    current.requireStaff();
    var currentCampaignIds = campaigns.findOpen(java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC))
        .stream().map(RegistrationCampaign::getId).toList();
    Specification<Registration> spec =
        (root, query, cb) -> {
          var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
          predicates.add(currentCampaignIds.isEmpty() ? cb.disjunction()
              : root.get("campaign").get("id").in(currentCampaignIds));
          if (has(request.studentName())) {
            var sub = query.subquery(String.class);
            var student = sub.from(Student.class);
            sub.select(student.get("id"))
                .where(
                    cb.like(cb.lower(student.get("fullName")), like(request.studentName()), '\\'));
            predicates.add(root.get("studentId").in(sub));
          }
          if (has(request.campaign()))
            predicates.add(cb.equal(root.get("campaign").get("id"), request.campaign()));
          if (has(request.room()))
            predicates.add(cb.equal(root.get("room").get("id"), request.room()));
          return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    var page =
        registrations.findAll(
            spec,
            PageRequest.of(
                request.page(),
                request.size(),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"))));
    var studentMap = new HashMap<String, Student>();
    students
        .findAllById(page.getContent().stream().map(Registration::getStudentId).distinct().toList())
        .forEach(s -> studentMap.put(s.getId(), s));
    return PageResponse.from(
        page.map(
            r -> {
              var student = studentMap.get(r.getStudentId());
              var account = accounts.findById(r.getRoom().getId()).orElse(null);
              String representative = account == null ? null : account.getRepresentativeId();
              boolean resident =
                  beds.findByRoomIdOrderByCodeAsc(r.getRoom().getId()).stream()
                      .anyMatch(
                          b ->
                              b.getStatus() == BedStatus.OCCUPIED
                                  && r.getStudentId().equals(b.getStudentId()));
              return new Row(
                  r.getId(),
                  r.getStudentId(),
                  student == null ? null : student.getStudentCode(),
                  student == null ? r.getStudentId() : student.getFullName(),
                  r.getCampaign() == null ? null : r.getCampaign().getCode(),
                  r.getCampaign() == null ? null : r.getCampaign().getName(),
                  r.getRoom().getId(),
                  r.getRoom().getCode(),
                  r.getBed().getCode(),
                  r.getStatus().name().toLowerCase(Locale.ROOT),
                  r.getCreatedAt(),
                  representative,
                  representative == null
                      ? null
                      : users
                          .findById(representative)
                          .map(User::getFullName)
                          .orElse(representative),
                  resident,
                  r.getStayStartDate(),
                  r.getStayEndDate(),
                  r.getBilledMonths(),
                  r.getTotalMonths(),
                  r.isBedHandoverPending());
            }));
  }

  @Transactional(readOnly = true)
  public FilterOptions options() {
    current.requireStaff();
    return new FilterOptions(
        campaigns.findOpen(java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC)).stream()
            .map(campaign -> new Option(campaign.getId(), campaign.getCode() + " · " + campaign.getName()))
            .toList(),
        rooms.findRepresentativeFilterOptions().stream()
            .map(r -> new Option((String) r[0], (String) r[1]))
            .toList());
  }

  private boolean has(String value) {
    return value != null && !value.isBlank();
  }

  private String like(String value) {
    return "%"
        + value
            .trim()
            .toLowerCase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        + "%";
  }
}
