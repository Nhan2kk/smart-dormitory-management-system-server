package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.myrequests.DepartureCheckResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BillSourceType;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BillType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityAccount;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityAccountRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityBillRepository;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityDirectory;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** Điều kiện gửi yêu cầu chuyển/trả phòng: trưởng phòng phải bàn giao, hết nợ điện nước và công nợ cá nhân. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DepartureCheckServiceTest {
    private static final String ROOM = "room";
    private static final String ME = "me";
    private static final String MATE = "mate";

    @Mock private RoomRepository rooms;
    @Mock private RoomUtilityAccountRepository accounts;
    @Mock private RoomUtilityBillRepository utilityBills;
    @Mock private RoomUtilityDirectory directory;
    @InjectMocks private RoomUtilityService roomUtilities;

    private final BillService billService = mock(BillService.class);
    private DepartureCheckService service;

    @BeforeEach
    void setUp() {
        Room room = new Room();
        room.setId(ROOM);
        when(rooms.findById(ROOM)).thenReturn(Optional.of(room));
        service = new DepartureCheckService(
                roomUtilities, billService, mock(ResidencyRecordService.class), mock(CurrentUserService.class));
        givenRoom(MATE, ME, MATE);
        givenUtilityBills();
    }

    @Test
    void memberWithoutDebtCanSend() {
        assertDoesNotThrow(() -> service.requireReady(ME, ROOM));
    }

    @Test
    void representativeMustHandOverFirst() {
        givenRoom(ME, ME, MATE);

        DepartureCheckResponse check = blocked();

        assertTrue(check.needsHandover());
        assertTrue(check.utilityBills().isEmpty());
    }

    @Test
    void lastMemberHasNobodyToHandOverTo() {
        givenRoom(ME, ME);

        assertDoesNotThrow(() -> service.requireReady(ME, ROOM));
    }

    @Test
    void unpaidUtilityBillBlocksEvenWhenOthersStay() {
        givenUtilityBills(utilityBill("b1", RoomUtilityBill.STATUS_PENDING, ME, MATE));

        DepartureCheckResponse check = blocked();

        assertFalse(check.needsHandover());
        assertEquals("b1", check.utilityBills().get(0).id());
    }

    @Test
    void ignoresPaidBillsAndPeriodsBeforeStudentMovedIn() {
        givenUtilityBills(
                utilityBill("paid", RoomUtilityBill.STATUS_PAID, ME, MATE),
                utilityBill("before", RoomUtilityBill.STATUS_OVERDUE, MATE));

        assertDoesNotThrow(() -> service.requireReady(ME, ROOM));
    }

    @Test
    void lastMemberMustClearEveryRoomBill() {
        givenRoom(ME, ME);
        givenUtilityBills(utilityBill("before", RoomUtilityBill.STATUS_OVERDUE, MATE));

        assertEquals(1, blocked().utilityBills().size());
    }

    @Test
    void personalDebtBlocksButSettledBillsDoNot() {
        when(billService.findAllForStudent(ME)).thenReturn(List.of(
                bill("pending", BillStatus.PENDING),
                bill("failed", BillStatus.FAILED),
                bill("paid", BillStatus.PAID),
                bill("cancelled", BillStatus.CANCELLED)));

        assertEquals(List.of("pending", "failed"), blocked().bills().stream().map(b -> b.id()).toList());
    }

    private DepartureCheckResponse blocked() {
        ApiException error = assertThrows(ApiException.class, () -> service.requireReady(ME, ROOM));
        assertEquals(DepartureCheckService.NOT_READY_CODE, error.getCode());
        return (DepartureCheckResponse) error.getDetails();
    }

    private void givenRoom(String representative, String... members) {
        RoomUtilityAccount account = new RoomUtilityAccount();
        Student student = new Student();
        student.setId(representative);
        account.setRepresentative(student);
        when(accounts.findById(ROOM)).thenReturn(Optional.of(account));
        when(directory.members(ROOM)).thenReturn(Arrays.asList(members));
    }

    private void givenUtilityBills(RoomUtilityBill... bills) {
        when(utilityBills.findByRoom_IdOrderByPeriodToDesc(ROOM)).thenReturn(List.of(bills));
    }

    private RoomUtilityBill utilityBill(String id, String status, String... members) {
        RoomUtilityBill bill = new RoomUtilityBill();
        bill.setId(id);
        bill.setStatus(status);
        bill.setAmount(BigDecimal.TEN);
        when(directory.billMembers(bill)).thenReturn(Arrays.asList(members));
        return bill;
    }

    private static Bill bill(String id, BillStatus status) {
        Bill bill = new Bill();
        bill.setId(id);
        bill.setStatus(status);
        bill.setAmount(BigDecimal.TEN);
        bill.setBillType(BillType.MAINTENANCE_COST);
        bill.setSourceType(BillSourceType.SUPPORT_MAINTENANCE_REQUEST);
        return bill;
    }
}
