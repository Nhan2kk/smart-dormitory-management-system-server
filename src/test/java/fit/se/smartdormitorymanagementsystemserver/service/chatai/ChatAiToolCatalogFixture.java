package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import static org.mockito.Mockito.mock;

import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.SupportMaintenanceRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AdminDashboardService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.IotIncidentService;
import fit.se.smartdormitorymanagementsystemserver.service.MyRequestsService;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import fit.se.smartdormitorymanagementsystemserver.service.StudentRegistrationCampaignService;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import fit.se.smartdormitorymanagementsystemserver.service.StudentUtilitiesService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.DormOverviewTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.IotIncidentsTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.PendingRegistrationsTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.PendingRequestsTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.ReceivablesSummaryTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.StudentBillsTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.StudentDebtSummaryTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.StudentLookupTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.StudentProfileTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.StudentRegistrationTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.StudentRequestsTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.StudentResidencyTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.StudentRoomUtilityTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.StudentStatisticsTool;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.tools.VacantRoomsTool;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerService;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.StudentDebtService;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** Toàn bộ công cụ thật với service nghiệp vụ giả, dùng để kiểm tra danh mục và phân quyền. */
final class ChatAiToolCatalogFixture {
    final ChatAiDataShaper shaper = new ChatAiDataShaper(JsonMapper.builder().build());
    final CurrentUserService currentUserService = mock(CurrentUserService.class);
    final StudentService studentService = mock(StudentService.class);
    final StudentDebtService studentDebtService = mock(StudentDebtService.class);
    final MyRequestsService myRequestsService = mock(MyRequestsService.class);
    final ChatAiCallerResolver callerResolver = mock(ChatAiCallerResolver.class);
    final ResidencyRecordService residencyRecordService = mock(ResidencyRecordService.class);
    final RoomUtilityService roomUtilityService = mock(RoomUtilityService.class);
    final StudentUtilitiesService studentUtilitiesService = mock(StudentUtilitiesService.class);
    final AdminDashboardService dashboardService = mock(AdminDashboardService.class);
    final RegistrationRepository registrationRepository = mock(RegistrationRepository.class);
    final StudentRegistrationCampaignService campaignService = mock(StudentRegistrationCampaignService.class);
    final BedRepository bedRepository = mock(BedRepository.class);
    final RoomTransferRequestRepository transferRepository = mock(RoomTransferRequestRepository.class);
    final RoomCheckoutRequestRepository checkoutRepository = mock(RoomCheckoutRequestRepository.class);
    final SupportMaintenanceRequestRepository maintenanceRepository =
            mock(SupportMaintenanceRequestRepository.class);
    final List<ChatAiTool> tools = List.of(
            new StudentProfileTool(shaper, currentUserService, studentService),
            new StudentResidencyTool(shaper, currentUserService, residencyRecordService),
            new StudentDebtSummaryTool(shaper, studentDebtService),
            new StudentBillsTool(shaper, studentDebtService),
            new StudentRoomUtilityTool(
                    shaper, currentUserService, residencyRecordService, roomUtilityService,
                    studentUtilitiesService),
            new StudentRequestsTool(shaper, myRequestsService, callerResolver),
            new StudentRegistrationTool(
                    shaper, currentUserService, registrationRepository, campaignService),
            new DormOverviewTool(shaper, dashboardService),
            new ReceivablesSummaryTool(shaper, mock(PaymentLedgerService.class)),
            new VacantRoomsTool(shaper, bedRepository),
            new IotIncidentsTool(shaper, mock(IotIncidentService.class)),
            new PendingRequestsTool(
                    shaper,
                    transferRepository,
                    checkoutRepository,
                    maintenanceRepository,
                    callerResolver),
            new PendingRegistrationsTool(shaper, mock(RegistrationService.class)),
            new StudentStatisticsTool(shaper, studentService),
            new StudentLookupTool(shaper, studentService));
    final ChatAiToolRegistry registry = new ChatAiToolRegistry(tools);
}
