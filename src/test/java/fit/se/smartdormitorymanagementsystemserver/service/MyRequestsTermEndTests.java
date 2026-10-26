package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutRequestType;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;

class MyRequestsTermEndTests {
    @Test void studentListPreservesTermEndTypeForMobileBadge() {
        CurrentUserService current = mock(CurrentUserService.class);
        Student student = new Student();
        student.setId("student");
        when(current.getCurrentStudent()).thenReturn(student);
        RoomCheckoutRequest request = new RoomCheckoutRequest();
        request.setId("term-end");
        request.setRequestType(RoomCheckoutRequestType.TERM_END);
        request.setReason("Hết kỳ lưu trú");
        request.setStatus(RoomCheckoutStatus.PENDING);
        request.setSubmittedAt(OffsetDateTime.now());
        RoomCheckoutRequestRepository checkouts = mock(RoomCheckoutRequestRepository.class);
        when(checkouts.findByStudent_Id(eq("student"), any())).thenReturn(new PageImpl<>(List.of(request)));
        MyRequestsService service = new MyRequestsService(mock(RoomTransferRequestRepository.class), checkouts,
                mock(SupportMaintenanceRequestRepository.class), current, mock(BillService.class));
        var result = service.getMine(0, 20, "roomCheckout", null, null, null);
        assertEquals("term_end", result.content().getFirst().requestType());
        assertEquals("roomCheckout", result.content().getFirst().kind());
        request.setRequestType(null);
        assertEquals("normal", service.getMine(0, 20, "roomCheckout", null, null, null).content().getFirst().requestType());
    }
}
