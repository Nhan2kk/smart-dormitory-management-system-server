package fit.se.smartdormitorymanagementsystemserver.models;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.mappingtestconfig.RelationshipTestApplication;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.security.JwtService;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;
import fit.se.smartdormitorymanagementsystemserver.service.*;
import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Committed fixtures let each HTTP call exercise its own real service transaction and detached DTO. */
@SpringBootTest(classes = RelationshipTestApplication.class,
        properties = "spring.config.location=classpath:application-relationship-test.properties")
@AutoConfigureMockMvc
@ContextConfiguration(initializers = RelationshipApiTestSupport.DatabaseGuard.class)
public abstract class RelationshipApiTestSupport {
    public static class DatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        @Override
        public void initialize(ConfigurableApplicationContext context) {
            var environment = context.getEnvironment();
            String url = environment.getProperty("spring.datasource.url", "");
            if (!(url.startsWith("jdbc:h2:mem:relationship_api")
                    || url.matches("jdbc:postgresql://127\\.0\\.0\\.1:\\d+/mapping_api_test(?:\\?.*)?"))
                    || !"never".equals(environment.getProperty("spring.sql.init.mode"))
                    || environment.getPropertySources().stream().anyMatch(source -> source.getName().contains(".env"))) {
                throw new IllegalStateException("Refusing to initialize relationship API tests outside the isolated test database");
            }
        }
    }
    @Autowired protected MockMvc mvc;
    @Autowired protected EntityManager entityManager;
    @Autowired protected PlatformTransactionManager transactionManager;
    @Autowired protected JwtService jwt;
    @Autowired protected UserRepository users;
    @Autowired protected DataSource dataSource;
    @Autowired protected ConfigurableEnvironment environment;

    @MockitoBean protected NotifyRepository notifications;
    @MockitoBean protected AuditLogRepository auditLogs;
    @MockitoBean protected AnnouncementRepository announcements;
    @MockitoBean protected MongoTemplate mongo;
    @MockitoBean protected ChatHistoryRepository chatHistory;
    @MockitoBean protected NotifyService notifyService;
    @MockitoBean protected AuditLogService auditService;
    @MockitoBean protected BusinessNotifier businessNotifier;
    @MockitoBean protected CloudinaryStorageService cloudinary;
    @MockitoBean protected PasswordResetCodeSender resetCodeSender;
    @MockitoBean protected UtilityTelemetryClient telemetry;
    @MockitoBean protected AiAnomalyModelClient anomalyClient;
    @MockitoBean protected AiChatClient chatClient;
    @MockitoBean protected AiDocumentClient documentClient;

    protected User admin;
    protected Student student;
    protected Student otherStudent;
    protected Employee employee;
    protected Room room;
    protected Registration registration;
    protected ResidencyRecord residency;
    protected CheckInRecord checkIn;
    protected Bill bill;
    protected RoomTransferRequest transfer;
    protected RoomCheckoutRequest checkout;
    protected SupportMaintenanceRequest maintenance;
    protected RoomUtilityBill roomBill;
    protected IotIncident incident;

    @BeforeEach
    void committedFixtures() throws Exception {
        try (var connection = dataSource.getConnection()) {
            String url = connection.getMetaData().getURL();
            assertTrue(url.startsWith("jdbc:h2:mem:relationship_api")
                    || url.matches("jdbc:postgresql://127\\.0\\.0\\.1:\\d+/mapping_api_test(?:\\?.*)?"), url);
        }
        assertTrue(environment.getPropertySources().stream().noneMatch(source -> source.getName().contains(".env")));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            try {
                var session = entityManager.unwrap(Session.class);
                var fixtures = new EntityRelationshipMappingTests.Fixtures(session);
                admin = users.findByUsername("admin").orElseGet(() -> {
                    try {
                        var value = (User) fixtures.build(User.class);
                        value.setUsername("admin");
                        value.setRole(UserRole.ADMIN);
                        session.persist(value);
                        return value;
                    } catch (Exception error) { throw new IllegalStateException(error); }
                });
                student = (Student) fixtures.persist(Student.class);
                student.setFullName("Mapping Student " + student.getId());
                student.setEnrollmentDate(LocalDate.of(2025, 9, 1));
                otherStudent = (Student) fixtures.persist(Student.class);
                employee = (Employee) fixtures.persist(Employee.class);
                employee.setRole(UserRole.EMPLOYEE);
                for (int i = 0; i < 8; i++) fixtures.persist(Student.class);
                if (session.createQuery("select count(p) from RolePermission p where p.role = :role", Long.class)
                        .setParameter("role", UserRole.STUDENT).getSingleResult() == 0) {
                    for (String permission : PermissionCatalog.STUDENT_ASSIGNABLE_CODES) {
                        var grant = new RolePermission();
                        grant.setRole(UserRole.STUDENT);
                        grant.setPermissionCode(permission);
                        grant.setGrantedBy("SYSTEM");
                        session.persist(grant);
                    }
                }
                if (session.createQuery("select count(p) from RolePermission p where p.role = :role", Long.class)
                        .setParameter("role", UserRole.EMPLOYEE).getSingleResult() == 0) {
                    for (String permission : List.of("hoa_don.xem", "dang_ky.xem")) {
                        var grant = new RolePermission();
                        grant.setRole(UserRole.EMPLOYEE);
                        grant.setPermissionCode(permission);
                        grant.setGrantedBy("SYSTEM");
                        session.persist(grant);
                    }
                }
                room = (Room) fixtures.persist(Room.class);
                room.setCode("R" + UUID.randomUUID().toString().substring(0, 8));
                var bed = (Bed) fixtures.build(Bed.class);
                bed.setRoom(room);
                bed.setStudent(student);
                bed.setStatus(BedStatus.OCCUPIED);
                session.persist(bed);
                var otherBed = (Bed) fixtures.build(Bed.class);
                otherBed.setRoom(room);
                otherBed.setStudent(otherStudent);
                otherBed.setStatus(BedStatus.OCCUPIED);
                session.persist(otherBed);
                registration = (Registration) fixtures.build(Registration.class);
                registration.setStudent(student);
                registration.setRoom(room);
                registration.setBed(bed);
                registration.setStatus(RegistrationStatus.APPROVED);
                session.persist(registration);
                residency = (ResidencyRecord) fixtures.build(ResidencyRecord.class);
                residency.setStudent(student);
                residency.setRoom(room);
                residency.setBed(bed);
                residency.setRegistration(registration);
                residency.setStudentCode(student.getStudentCode());
                session.persist(residency);
                checkIn = (CheckInRecord) fixtures.build(CheckInRecord.class);
                checkIn.setStudent(student);
                checkIn.setRegistration(registration);
                checkIn.setRoom(room);
                checkIn.setBed(bed);
                session.persist(checkIn);
                bill = (Bill) fixtures.build(Bill.class);
                bill.setStudent(student);
                session.persist(bill);
                transfer = (RoomTransferRequest) fixtures.build(RoomTransferRequest.class);
                transfer.setStudent(student);
                transfer.setOriginCheckIn(checkIn);
                session.persist(transfer);
                checkout = (RoomCheckoutRequest) fixtures.build(RoomCheckoutRequest.class);
                checkout.setStudent(student);
                session.persist(checkout);
                maintenance = (SupportMaintenanceRequest) fixtures.build(SupportMaintenanceRequest.class);
                maintenance.setStudent(student);
                maintenance.setBill(bill);
                maintenance.setOriginCheckInAsset((Asset) fixtures.persist(Asset.class));
                session.persist(maintenance);
                roomBill = (RoomUtilityBill) fixtures.build(RoomUtilityBill.class);
                roomBill.setRoom(room);
                roomBill.setRoomCode(room.getCode());
                roomBill.setMemberIds(student.getId() + "," + otherStudent.getId());
                roomBill.setRepresentative(student);
                roomBill.setDueAt(Instant.now().plusSeconds(86400));
                session.persist(roomBill);
                var account = new RoomUtilityAccount();
                account.setRoom(room);
                account.setRepresentative(student);
                session.persist(account);
                incident = (IotIncident) fixtures.build(IotIncident.class);
                incident.setRoom(room);
                incident.setRoomCode(room.getCode());
                incident.setAcknowledgedBy(admin);
                session.persist(incident);
                session.flush();
            } catch (Exception error) { throw new IllegalStateException(error); }
        });
    }

    protected String token(User user) { return "Bearer " + jwt.generateAccessToken(user); }
}
