package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceConfirmRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.IssueLocation;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceIssueType;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenancePriority;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceSource;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.SupportMaintenanceFeedbackRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.SupportMaintenanceRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** BQL tiếp nhận báo cáo sự cố khi nhận phòng thì tài sản liên quan chuyển sang Bảo trì. */
class SupportMaintenanceReceiveTests {
    private SupportMaintenanceRequestRepository requests;
    private AssetService assets;
    private SupportMaintenanceRequestService service;

    @BeforeEach
    void setUp() {
        requests = mock(SupportMaintenanceRequestRepository.class);
        assets = mock(AssetService.class);
        var currentUser = mock(CurrentUserService.class);
        var staff = new User();
        staff.setUsername("employee01");
        when(currentUser.getCurrentUser()).thenReturn(staff);
        var student = new Student();
        student.setId("s1");
        when(currentUser.getCurrentStudent()).thenReturn(student);
        when(requests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service = new SupportMaintenanceRequestService(
                requests,
                currentUser,
                mock(ResidencyRecordService.class),
                mock(AttachmentService.class),
                assets,
                mock(BillService.class),
                mock(SupportMaintenanceFeedbackRepository.class),
                mock(BusinessNotifier.class),
                7);
    }

    private SupportMaintenanceRequest pending(String assetId) {
        var request = new SupportMaintenanceRequest();
        request.setId("req-1");
        request.setStudent(EntityReferenceFixtures.reference(Student.class, "s1"));
        request.setStatus(SupportMaintenanceStatus.PENDING);
        request.setIssueType(SupportMaintenanceIssueType.ELECTRICAL);
        request.setIssueLocation(IssueLocation.ROOM);
        request.setPriority(SupportMaintenancePriority.MEDIUM);
        request.setSource(assetId != null ? SupportMaintenanceSource.CHECK_IN : SupportMaintenanceSource.STUDENT_SUBMITTED);
        request.setOriginCheckInAsset(EntityReferenceFixtures.reference(Asset.class, assetId));
        when(requests.findById("req-1")).thenReturn(Optional.of(request));
        return request;
    }

    @Test
    void receivingCheckInIncidentPutsAssetUnderMaintenance() {
        var request = pending("asset-1");
        service.receive("req-1", null);
        assertEquals(SupportMaintenanceStatus.RECEIVED, request.getStatus());
        verify(assets).markUnderMaintenance("asset-1");
    }

    @Test
    void ordinaryRequestWithoutAssetLeavesAssetsAlone() {
        pending(null);
        service.receive("req-1", null);
        verify(assets, never()).markUnderMaintenance(anyString());
    }

    @Test
    void rejectingOrReceivingTwiceDoesNotTouchTheAsset() {
        var request = pending("asset-1");
        service.reject("req-1", null);
        verify(assets, never()).markUnderMaintenance(anyString());
        assertThrows(ApiException.class, () -> service.receive("req-1", null));
        assertEquals(SupportMaintenanceStatus.REJECTED, request.getStatus());
    }

    private SupportMaintenanceRequest repaired(String assetId, OffsetDateTime repairedAt) {
        var request = pending(assetId);
        request.setStatus(SupportMaintenanceStatus.REPAIRED);
        request.setRepairedAt(repairedAt);
        return request;
    }

    @Test
    void studentConfirmingRepairReturnsAssetToGood() {
        var request = repaired("asset-1", OffsetDateTime.now());
        service.confirmByStudent("req-1", new SupportMaintenanceConfirmRequest("done", "Đã sửa", List.of()));
        assertEquals(SupportMaintenanceStatus.COMPLETED, request.getStatus());
        verify(assets).markRepairedGood("asset-1");
    }

    @Test
    void studentReportingNotFixedKeepsAssetUnderMaintenance() {
        var request = repaired("asset-1", OffsetDateTime.now());
        service.confirmByStudent("req-1", new SupportMaintenanceConfirmRequest("not_done", "Vẫn hỏng", List.of()));
        assertEquals(SupportMaintenanceStatus.REOPENED, request.getStatus());
        verify(assets).markUnderMaintenance("asset-1");
        verify(assets, never()).markRepairedGood(anyString());
    }

    @Test
    void scheduledAutoConfirmAfterSevenDaysReturnsAssetToGood() {
        var request = repaired("asset-1", OffsetDateTime.now().minusDays(8));
        when(requests.findByStatusAndRepairedAtBefore(any(), any())).thenReturn(List.of(request));
        service.autoConfirmDueRequests();
        assertEquals(SupportMaintenanceStatus.COMPLETED, request.getStatus());
        assertEquals("system", request.getCompletedBy());
        verify(assets).markRepairedGood("asset-1");
    }

    @Test
    void completingRequestWithoutAssetLeavesAssetsAlone() {
        repaired(null, OffsetDateTime.now());
        service.confirmByStudent("req-1", new SupportMaintenanceConfirmRequest("done", null, List.of()));
        verify(assets, never()).markRepairedGood(anyString());
    }
}
