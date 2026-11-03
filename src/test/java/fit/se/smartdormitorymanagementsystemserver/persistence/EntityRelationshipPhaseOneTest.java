package fit.se.smartdormitorymanagementsystemserver.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.controller.RoomController;
import fit.se.smartdormitorymanagementsystemserver.controller.RoomUtilityManagementController;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.exception.GlobalExceptionHandler;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.*;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.ChatAiQueryableRegistry;
import fit.se.smartdormitorymanagementsystemserver.service.room.RoomDeletionPolicy;
import jakarta.persistence.EntityManager;
import jakarta.persistence.metamodel.ManagedType;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.MediaType;

/** Isolated persistence checks: never loads .env, Spring Boot, migrations, seeds or external services. */
class EntityRelationshipPhaseOneTest {
    private static LocalContainerEntityManagerFactoryBean factory;
    private EntityManager em;

    @BeforeAll
    static void schema() {
        factory = new LocalContainerEntityManagerFactoryBean();
        String url = System.getProperty("entity.test.jdbc.url",
                "jdbc:h2:mem:entity_phase_one;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,KEY");
        // create-drop must never be allowed against a configured remote/application database.
        if (!url.startsWith("jdbc:h2:mem:entity_phase_one")
                && !url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/entity_phase_one")) {
            throw new IllegalArgumentException("Use only the isolated entity_phase_one test database");
        }
        factory.setDataSource(new DriverManagerDataSource(url,
                url.startsWith("jdbc:postgresql:") ? "entity_test" : "sa", ""));
        factory.setPackagesToScan("fit.se.smartdormitorymanagementsystemserver.models");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of(
                "hibernate.hbm2ddl.auto", "create-drop",
                "hibernate.hbm2ddl.halt_on_error", "true",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy",
                "hibernate.generate_statistics", "true"));
        factory.afterPropertiesSet();
    }

    @AfterAll
    static void closeSchema() { if (factory != null) factory.destroy(); }

    @BeforeEach
    void begin() { em = factory.getObject().createEntityManager(); em.getTransaction().begin(); }

    @AfterEach
    void rollback() {
        SecurityContextHolder.clearContext();
        if (em != null) {
            if (em.getTransaction().isActive()) em.getTransaction().rollback();
            em.close();
        }
    }

    @Test
    void keepsAllEntitiesAndRemovesOnlyTheFourPlannedAssociations() {
        assertEquals(53, em.getMetamodel().getEntities().size());
        assertThrows(IllegalArgumentException.class, () -> em.getMetamodel().entity(Room.class).getAttribute("building"));
        assertFalse(em.getMetamodel().entity(Room.class).getAttribute("legacyBuildingId").isAssociation());
        for (Class<?> type : List.of(RoomUtilityReport.class, RoomUtilityViolation.class, RoomUtilityDisciplineProposal.class)) {
            var entity = em.getMetamodel().entity(type);
            assertThrows(IllegalArgumentException.class, () -> entity.getAttribute("room"));
            assertTrue(entity.getAttribute("bill").isAssociation());
            assertFalse(entity.getAttribute("legacyRoomId").isAssociation());
        }
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void initializesEveryJpaRepositoryAndValidatesDeclaredQueries() throws Exception {
        var repositories = new JpaRepositoryFactory(em);
        Path directory = Path.of("target/classes/fit/se/smartdormitorymanagementsystemserver/repository");
        int count = 0;
        try (var paths = Files.list(directory)) {
            for (Path path : paths.filter(p -> p.getFileName().toString().endsWith("Repository.class")).toList()) {
                String simple = path.getFileName().toString().replace(".class", "");
                Class<?> type = Class.forName("fit.se.smartdormitorymanagementsystemserver.repository." + simple);
                if (type.isInterface() && JpaRepository.class.isAssignableFrom(type)) {
                    assertNotNull(repositories.getRepository((Class) type), simple);
                    count++;
                }
            }
        }
        assertTrue(count >= 45, "Expected the server's complete JPA repository catalog");
    }

    @Test
    @SuppressWarnings("unchecked")
    void everyAllowlistedAiPathStillExistsInThePersistentModel() throws Exception {
        var method = ChatAiQueryableRegistry.class.getDeclaredMethod("catalog");
        method.setAccessible(true);
        var catalog = (List<ChatAiQueryableRegistry.Entity>) method.invoke(null);
        for (var entry : catalog) {
            for (var field : entry.fields()) {
                ManagedType<?> type = em.getMetamodel().managedType(entry.entityClass());
                String[] parts = field.path().split("\\.");
                for (int i = 0; i < parts.length; i++) {
                    var attribute = type.getAttribute(parts[i]);
                    if (i + 1 < parts.length) type = em.getMetamodel().managedType(attribute.getJavaType());
                }
            }
        }
    }

    @Test
    void roomQueriesUseTheFloorAndKeepTheRollbackColumnSynchronized() {
        Building first = building("A"), second = building("B");
        Floor floor = floor(first);
        Room room = room(floor);
        em.flush();
        assertEquals(first.getId(), column("rooms", "building_id", room.getId()));
        var rooms = new JpaRepositoryFactory(em).getRepository(RoomRepository.class);
        var page = rooms.findAll((root, query, cb) -> cb.equal(root.get("floor").get("building").get("id"), first.getId()), PageRequest.of(0, 10));
        assertEquals(1, page.getTotalElements());
        assertTrue(Hibernate.isInitialized(page.getContent().getFirst().getFloor()));
        assertEquals(1, rooms.findByFloor_Building_Id(first.getId()).size());
        assertEquals(1, rooms.countByFloor_Building_Id(first.getId()));
        floor.setBuilding(second);
        rooms.synchronizeLegacyBuilding(floor.getId(), second.getId());
        em.flush();
        assertEquals(second.getId(), column("rooms", "building_id", room.getId()));
        assertEquals(second.getId(), room.getBuilding().getId());
        em.clear();
        var fetched = rooms.findAll((root, query, cb) -> cb.conjunction(), PageRequest.of(0, 10)).getContent().getFirst();
        assertTrue(Hibernate.isInitialized(fetched.getFloor()));
        assertTrue(Hibernate.isInitialized(fetched.getBuilding()));
    }

    @Test
    void utilityChildrenDeriveTheirRoomAndContinueWritingExistingNotNullColumns() {
        Room room = room(floor(building("A")));
        RoomUtilityBill bill = bill(room);
        Student student = student();
        RoomUtilityReport report = report(bill, student);
        RoomUtilityViolation violation = violation(bill, student);
        RoomUtilityDisciplineProposal proposal = proposal(bill);
        em.flush();
        assertEquals(room.getId(), column("room_utility_report", "room_id", report.getId()));
        assertEquals(room.getId(), column("room_utility_violation", "room_id", violation.getId()));
        assertEquals(room.getId(), column("room_utility_discipline_proposal", "room_id", proposal.getId()));
        em.clear();
        var repos = new JpaRepositoryFactory(em);
        var loaded = repos.getRepository(RoomUtilityViolationRepository.class)
                .findByBill_Room_IdOrderByCreatedAtDesc(room.getId()).getFirst();
        assertEquals(room.getId(), loaded.roomId());
        assertEquals("historical-room", loaded.getRoomCode());
        assertTrue(Hibernate.isInitialized(loaded.getBill()));
        loaded.setRevokeReason("Updated without rewriting history");
        em.flush();
        assertEquals(room.getId(), column("room_utility_violation", "room_id", loaded.getId()));
        assertEquals(room.getId(), em.find(RoomUtilityReport.class, report.getId()).getRoom().getId());
        assertEquals(room.getId(), em.find(RoomUtilityDisciplineProposal.class, proposal.getId()).roomId());
        var policy = new RoomDeletionPolicy(em).inspect(room.getId());
        assertFalse(policy.deletable());
        assertTrue(policy.usages().stream().anyMatch(u -> u.code().equals("UTILITY_REPORTS")));
        assertTrue(policy.usages().stream().anyMatch(u -> u.code().equals("UTILITY_VIOLATIONS")));
        assertTrue(policy.usages().stream().anyMatch(u -> u.code().equals("UTILITY_DISCIPLINE")));
    }

    @Test
    void issuedBillCannotBeReassignedToAnotherRoom() {
        Floor floor = floor(building("A"));
        Room first = room(floor), second = room(floor);
        RoomUtilityBill bill = bill(first);
        em.flush();
        assertThrows(IllegalStateException.class, () -> bill.setRoom(second));
        assertThrows(IllegalStateException.class, () -> bill.setRoom(null));
        assertEquals(first.getId(), column("room_utility_bill", "room_id", bill.getId()));
    }

    @Test
    void facilityAggregatesExecuteWithTheNewBuildingPath() {
        Building building = building("A");
        Room room = room(floor(building));
        Bed bed = new Bed(); bed.setRoom(room); bed.setCode("01"); bed.setStatus(BedStatus.AVAILABLE);
        em.persist(bed); em.flush();
        var beds = new JpaRepositoryFactory(em).getRepository(BedRepository.class);
        assertEquals(1, beds.countUsableBeds(BuildingStatus.ACTIVE, RoomStatus.MAINTENANCE));
        assertEquals(1, beds.countUsableBedsInBuildings(BuildingStatus.ACTIVE, RoomStatus.MAINTENANCE, List.of(building.getId())));
        assertEquals(1, beds.countBedsByRoomWithStatus(BedStatus.AVAILABLE).size());
        assertEquals(1, beds.countBedsByFloorInBuildings(BedStatus.AVAILABLE, RoomStatus.MAINTENANCE, List.of(building.getId())).size());
        assertEquals(1, beds.countCapacityByBuilding(BedStatus.MAINTENANCE, RoomStatus.MAINTENANCE, List.of(building.getId())).size());
        assertEquals(1, beds.findLocations(List.of(bed.getId())).size());
        assertEquals(1, beds.countBedsByRoom(BedStatus.AVAILABLE, RoomStatus.MAINTENANCE).size());
        assertEquals(1, beds.countBedsByRoomInBuilding(BedStatus.AVAILABLE, RoomStatus.MAINTENANCE, building.getId()).size());
        assertTrue(beds.findStudentIdsInBuildings(BedStatus.OCCUPIED, List.of(building.getId())).isEmpty());
        assertTrue(beds.countStudentsByBuilding(BedStatus.OCCUPIED).isEmpty());
        var dashboard = new AdminDashboardQueryRepository(em);
        assertEquals(1L, dashboard.countBedsByStatus().get(BedStatus.AVAILABLE));
        assertEquals(1, dashboard.countBedsByBuilding().size());
    }

    @Test
    void roomHttpCreateUpdateDetailAndFiltersKeepTheirExistingContract() throws Exception {
        Building building = building("API building"), other = building("Other");
        Floor floor = floor(building);
        var mvc = roomApi();
        authenticate("ROLE_ADMIN");
        String input = roomInput("API-01", building.getId(), floor.getId());
        var created = mvc.perform(post("/management/rooms").contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("API-01"))
                .andExpect(jsonPath("$.buildingId").value(building.getId()))
                .andExpect(jsonPath("$.buildingName").value("API building"))
                .andExpect(jsonPath("$.floorId").value(floor.getId()))
                .andExpect(jsonPath("$.beds.length()").value(2))
                .andExpect(jsonPath("$.legacyBuildingId").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String id = com.jayway.jsonpath.JsonPath.read(created, "$.id");
        mvc.perform(post("/management/rooms/update").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + id + "\",\"data\":" + roomInput("API-02", building.getId(), floor.getId()) + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("API-02"))
                .andExpect(jsonPath("$.buildingId").value(building.getId()));
        mvc.perform(post("/management/rooms/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"" + id + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.beds.length()").value(2));
        for (String endpoint : List.of("/search", "/searchRequest")) {
            mvc.perform(post("/management/rooms" + endpoint).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"page\":0,\"size\":10,\"buildingId\":\"" + building.getId() + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].buildingId").value(building.getId()));
        }
        mvc.perform(post("/management/rooms/search").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":10,\"buildingId\":\"" + other.getId() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post("/management/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content(roomInput("INVALID", other.getId(), floor.getId())))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Tầng không thuộc tòa đã chọn"));
        mvc.perform(post("/management/rooms/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"missing\"}"))
                .andExpect(status().isNotFound());
        em.flush();
        assertEquals(building.getId(), column("rooms", "building_id", id));
    }

    @Test
    void roomHttpPermissionsAndRequestValidationStillApply() throws Exception {
        var mvc = roomApi();
        authenticate("ROLE_STUDENT");
        mvc.perform(post("/management/rooms/search").contentType(MediaType.APPLICATION_JSON).content("{\"page\":0,\"size\":10}"))
                .andExpect(status().isForbidden());
        authenticate("ROLE_EMPLOYEE", "co_so_vat_chat.xem");
        mvc.perform(post("/management/rooms/search").contentType(MediaType.APPLICATION_JSON).content("{\"page\":0,\"size\":10}"))
                .andExpect(status().isOk());
        mvc.perform(post("/management/rooms").contentType(MediaType.APPLICATION_JSON).content(roomInput("DENIED", "building", "floor")))
                .andExpect(status().isForbidden());
        authenticate("ROLE_ADMIN");
        mvc.perform(post("/management/rooms").contentType(MediaType.APPLICATION_JSON)
                        .content(roomInput("", "building", "floor").replace("\"capacity\":2", "\"capacity\":0")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(post("/management/rooms").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Dữ liệu hoặc định dạng thời gian không hợp lệ"));
    }

    @Test
    void violationHttpRoomFilterAndResponseStayCompatible() throws Exception {
        Room room = room(floor(building("A"))), other = room(floor(building("B")));
        RoomUtilityBill bill = bill(room); Student student = student();
        RoomUtilityViolation violation = violation(bill, student); em.flush(); em.clear();
        var repos = new JpaRepositoryFactory(em);
        var directory = mock(RoomUtilityDirectory.class);
        when(directory.name(student.getId())).thenReturn("Test student");
        when(directory.studentCode(student.getId())).thenReturn(student.getStudentCode());
        var current = mock(CurrentUserService.class);
        var service = new RoomUtilityViolationService(new EntityReferenceResolver(em),
                repos.getRepository(RoomUtilityViolationRepository.class), repos.getRepository(RoomUtilityReportRepository.class),
                directory, mock(RoomUtilityNotifier.class), mock(RoomUtilityDisciplineService.class),
                mock(RoomUtilitySuspensionService.class), mock(BillMilestoneCalculator.class), current);
        var controller = new RoomUtilityManagementController(mock(RoomUtilityService.class),
                mock(RoomUtilityReportService.class), service, mock(RoomUtilityDisciplineService.class));
        var mvc = api(controller);
        authenticate("ROLE_ADMIN");
        mvc.perform(post("/management/room-utilities/violations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":\"" + room.getId() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(violation.getId()))
                .andExpect(jsonPath("$[0].billId").value(bill.getId()))
                .andExpect(jsonPath("$[0].roomId").value(room.getId()))
                .andExpect(jsonPath("$[0].roomCode").value("historical-room"))
                .andExpect(jsonPath("$[0].studentId").value(student.getId()))
                .andExpect(jsonPath("$[0].amount").value(10))
                .andExpect(jsonPath("$[0].legacyRoomId").doesNotExist());
        mvc.perform(post("/management/room-utilities/violations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":\"" + other.getId() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        verify(current, times(2)).requireStaff();
        authenticate("ROLE_STUDENT");
        mvc.perform(post("/management/room-utilities/violations").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoMoreInteractions(current);
    }

    private MockMvc roomApi() {
        var repos = new JpaRepositoryFactory(em);
        return api(new RoomController(new RoomService(new EntityReferenceResolver(em), repos.getRepository(RoomRepository.class),
                repos.getRepository(BuildingRepository.class), repos.getRepository(FloorRepository.class),
                repos.getRepository(BedRepository.class), repos.getRepository(StudentRepository.class),
                repos.getRepository(IotDeviceRepository.class), repos.getRepository(IotIncidentRepository.class))));
    }

    private MockMvc api(Object controller) {
        ProxyFactory proxy = new ProxyFactory(controller);
        proxy.setProxyTargetClass(true);
        proxy.addAdvisor(AuthorizationManagerBeforeMethodInterceptor.preAuthorize());
        return MockMvcBuilders.standaloneSetup(proxy.getProxy()).setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private void authenticate(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "test-user", "", java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList()));
    }

    private String roomInput(String code, String building, String floor) {
        return "{\"code\":\"" + code + "\",\"buildingId\":\"" + building + "\",\"floorId\":\"" + floor
                + "\",\"capacity\":2,\"price\":50,\"hasBunkBeds\":false}";
    }

    private Object column(String table, String column, String id) {
        return em.createNativeQuery("select " + column + " from " + table + " where id=:id", Object.class)
                .setParameter("id", id).getSingleResult();
    }

    private Building building(String name) {
        Building b = new Building(); b.setName(name); b.setStatus(BuildingStatus.ACTIVE); b.setBaseRoomPrice(BigDecimal.TEN);
        em.persist(b); return b;
    }

    private Floor floor(Building building) {
        Floor f = new Floor(); f.setBuilding(building); f.setName("Floor"); f.setStatus(FloorStatus.ACTIVE);
        f.setBaseRoomPrice(BigDecimal.TEN); em.persist(f); return f;
    }

    private Room room(Floor floor) {
        Room r = new Room(); r.setFloor(floor); r.setCode(UUID.randomUUID().toString().substring(0, 20));
        r.setStatus(RoomStatus.EMPTY); r.setCapacity(2); r.setPrice(BigDecimal.TEN); em.persist(r); return r;
    }

    private Student student() {
        Student s = new Student(); s.setStudentCode(UUID.randomUUID().toString().substring(0, 20));
        s.setUsername("student-" + UUID.randomUUID()); s.setEmail(UUID.randomUUID() + "@test.invalid");
        s.setPasswordHash("test-only"); s.setFullName("Test student"); em.persist(s); return s;
    }

    private RoomUtilityBill bill(Room room) {
        RoomUtilityBill b = new RoomUtilityBill(); b.setId(UUID.randomUUID().toString()); b.setRoom(room);
        b.setRoomCode("historical-room"); b.setPeriodFrom(Instant.parse("2026-01-01T00:00:00Z"));
        b.setPeriodTo(Instant.parse("2026-02-01T00:00:00Z")); b.setIssuedAt(b.getPeriodTo());
        b.setDueAt(b.getPeriodTo()); b.setMemberIds(""); b.setStatus(RoomUtilityBill.STATUS_PENDING); b.setAmount(BigDecimal.TEN);
        em.persist(b); return b;
    }

    private RoomUtilityReport report(RoomUtilityBill bill, Student student) {
        RoomUtilityReport r = new RoomUtilityReport(); r.setId(UUID.randomUUID().toString()); r.setBill(bill);
        r.setReporter(student); r.setContent("Test report"); em.persist(r); return r;
    }

    private RoomUtilityViolation violation(RoomUtilityBill bill, Student student) {
        RoomUtilityViolation v = new RoomUtilityViolation(); v.setId(UUID.randomUUID().toString()); v.setBill(bill);
        v.setRoomCode("historical-room"); v.setStudent(student); v.setReason(ViolationReason.values()[0]);
        v.setAmount(BigDecimal.TEN); v.setCreatedAt(Instant.now()); em.persist(v); return v;
    }

    private RoomUtilityDisciplineProposal proposal(RoomUtilityBill bill) {
        RoomUtilityDisciplineProposal p = new RoomUtilityDisciplineProposal(); p.setId(UUID.randomUUID().toString());
        p.setBill(bill); p.setRoomCode("historical-room"); p.setReason(DisciplineReason.values()[0]);
        p.setStatus(DisciplineStatus.values()[0]); em.persist(p); return p;
    }
}
