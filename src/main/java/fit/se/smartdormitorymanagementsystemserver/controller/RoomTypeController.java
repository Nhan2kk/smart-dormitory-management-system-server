package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.UpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.History;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Preview;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.PriceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Request;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Response;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTypeService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Đọc cần quyền xem CSVC; tạo/sửa/xóa loại và đổi giá cần quyền quản lý CSVC. */
@RestController
@RequestMapping("/management/room-types")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.xem')")
public class RoomTypeController {
    private static final String MANAGE = "hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')";

    private final RoomTypeService service;

    public RoomTypeController(RoomTypeService service) {
        this.service = service;
    }

    @ReadRateLimit(key = "roomType.search")
    @PostMapping("/search")
    public PageResponse<Response> search(@Valid @RequestBody Search request) {
        return service.search(request, false);
    }

    @PostMapping("/statistics")
    public Map<String, Object> statistics() {
        return service.statistics();
    }

    @PostMapping("/detail")
    public Response detail(@Valid @RequestBody IdRequest request) {
        return service.detail(request.id());
    }

    @PostMapping("/create")
    @PreAuthorize(MANAGE)
    public Response create(@Valid @RequestBody Request request) {
        return service.create(request);
    }

    @PostMapping("/update")
    @PreAuthorize(MANAGE)
    public Response update(@Valid @RequestBody UpdateRequest<Request> request) {
        return service.update(request.id(), request.data());
    }

    @PostMapping("/delete")
    @PreAuthorize(MANAGE)
    public void delete(@Valid @RequestBody IdRequest request) {
        service.delete(request.id());
    }

    @PostMapping("/price/preview")
    public Preview preview(@Valid @RequestBody PriceRequest request) {
        return service.preview(request);
    }

    @PostMapping("/price/change")
    @PreAuthorize(MANAGE)
    public History price(@Valid @RequestBody PriceRequest request) {
        return service.changePrice(request);
    }

    @PostMapping("/price/cancel")
    @PreAuthorize(MANAGE)
    public History cancel(@Valid @RequestBody IdRequest request) {
        return service.cancel(request.id());
    }

    @ReadRateLimit(key = "roomType.priceHistory")
    @PostMapping("/price/history/search")
    public PageResponse<History> history(@Valid @RequestBody Search request) {
        return service.history(request);
    }
}
