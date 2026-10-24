package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.myrequests.StudentRequestSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BillSourceType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.SupportMaintenanceRequestRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gộp 3 loại yêu cầu tự phục vụ (chuyển phòng / trả phòng / hỗ trợ & bảo trì) thành 1 danh sách
 * cho trang "Yêu cầu của tôi" (phương án A, STUDENT_FLOWS_FE_INTEGRATION.md mục 8) — gộp & sắp xếp
 * ở tầng ứng dụng vì mỗi loại yêu cầu là 1 bảng riêng, quy mô theo từng sinh viên nhỏ nên không cần
 * UNION ở tầng CSDL. */
@Service
public class MyRequestsService {
    private final RoomTransferRequestRepository roomTransferRequestRepository;
    private final RoomCheckoutRequestRepository roomCheckoutRequestRepository;
    private final SupportMaintenanceRequestRepository supportMaintenanceRequestRepository;
    private final CurrentUserService currentUserService;
    private final BillService billService;

    public MyRequestsService(
            RoomTransferRequestRepository roomTransferRequestRepository,
            RoomCheckoutRequestRepository roomCheckoutRequestRepository,
            SupportMaintenanceRequestRepository supportMaintenanceRequestRepository,
            CurrentUserService currentUserService,
            BillService billService) {
        this.roomTransferRequestRepository = roomTransferRequestRepository;
        this.roomCheckoutRequestRepository = roomCheckoutRequestRepository;
        this.supportMaintenanceRequestRepository = supportMaintenanceRequestRepository;
        this.currentUserService = currentUserService;
        this.billService = billService;
    }

    @Transactional(readOnly = true)
    public PageResponse<StudentRequestSummaryResponse> getMine(
            int page, int size, String kind, String keyword, String fromDate, String toDate) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
        String studentId = currentUserService.getCurrentStudent().getId();
        List<StudentRequestSummaryResponse> all = new ArrayList<>();

        if (kind == null || kind.isBlank() || kind.equalsIgnoreCase("roomTransfer")) {
            roomTransferRequestRepository
                    .findByStudentId(studentId, Pageable.unpaged())
                    .forEach(request -> all.add(toSummary(request)));
        }
        if (kind == null || kind.isBlank() || kind.equalsIgnoreCase("roomCheckout")) {
            roomCheckoutRequestRepository
                    .findByStudentId(studentId, Pageable.unpaged())
                    .forEach(request -> all.add(toSummary(request)));
        }
        if (kind == null || kind.isBlank() || kind.equalsIgnoreCase("supportMaintenance")) {
            supportMaintenanceRequestRepository
                    .findByStudentId(studentId, Pageable.unpaged())
                    .forEach(request -> all.add(toSummary(request)));
        }

        OffsetDateTime from = parseStart(fromDate);
        OffsetDateTime to = parseEnd(toDate);
        String normalizedKeyword = keyword != null && !keyword.isBlank() ? keyword.trim().toLowerCase() : null;

        List<StudentRequestSummaryResponse> filtered = all.stream()
                .filter(item -> from == null || !item.submittedAt().isBefore(from))
                .filter(item -> to == null || item.submittedAt().isBefore(to))
                .filter(item -> normalizedKeyword == null || item.summary().toLowerCase().contains(normalizedKeyword))
                .sorted(Comparator.comparing(StudentRequestSummaryResponse::submittedAt).reversed())
                .toList();

        int fromIndex = Math.min(page * size, filtered.size());
        int toIndex = Math.min(fromIndex + size, filtered.size());
        List<StudentRequestSummaryResponse> content = filtered.subList(fromIndex, toIndex);
        var pageable = Pageable.ofSize(size).withPage(page);
        return PageResponse.from(new PageImpl<>(content, pageable, filtered.size()));
    }

    private StudentRequestSummaryResponse toSummary(RoomTransferRequest request) {
        BillResponse bill =
                billService.findRepresentativeBySource(BillSourceType.ROOM_TRANSFER_REQUEST, request.getId());
        return new StudentRequestSummaryResponse(
                request.getId(),
                "roomTransfer",
                request.getReason(),
                request.getSubmittedAt(),
                request.getStatus().name().toLowerCase(),
                bill != null ? bill.id() : null,
                bill != null ? bill.status() : null,
                null);
    }

    private StudentRequestSummaryResponse toSummary(RoomCheckoutRequest request) {
        BillResponse bill =
                billService.findRepresentativeBySource(BillSourceType.ROOM_CHECKOUT_REQUEST, request.getId());
        return new StudentRequestSummaryResponse(
                request.getId(),
                "roomCheckout",
                request.getReason(),
                request.getSubmittedAt(),
                request.getStatus().name().toLowerCase(),
                bill != null ? bill.id() : null,
                bill != null ? bill.status() : null,
                request.getRequestType() != null ? request.getRequestType().name().toLowerCase(java.util.Locale.ROOT) : "normal");
    }

    private StudentRequestSummaryResponse toSummary(SupportMaintenanceRequest request) {
        BillResponse bill = billService.findByIdOrNull(request.getBillId());
        return new StudentRequestSummaryResponse(
                request.getId(),
                "supportMaintenance",
                request.getTitle(),
                request.getSubmittedAt(),
                request.getStatus().name().toLowerCase(),
                bill != null ? bill.id() : null,
                bill != null ? bill.status() : null,
                null);
    }

    private OffsetDateTime parseStart(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim()).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
        } catch (DateTimeParseException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "fromDate phải theo định dạng yyyy-MM-dd");
        }
    }

    private OffsetDateTime parseEnd(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim()).plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
        } catch (DateTimeParseException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "toDate phải theo định dạng yyyy-MM-dd");
        }
    }
}
