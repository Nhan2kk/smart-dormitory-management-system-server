package fit.se.smartdormitorymanagementsystemserver.persistence;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
class EntityRelationshipSimplificationTest {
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
    void keepsAllEntitiesAndRemovesAllTwentyFourPlannedAssociations() throws Exception {
        assertEquals(53, em.getMetamodel().getEntities().size());
        assertThrows(IllegalArgumentException.class, () -> em.getMetamodel().entity(Room.class).getAttribute("building"));
        assertThrows(IllegalArgumentException.class, () -> em.getMetamodel().entity(Room.class).getAttribute("legacyBuildingId"));
        for (Class<?> type : List.of(RoomUtilityReport.class, RoomUtilityViolation.class, RoomUtilityDisciplineProposal.class)) {
            var entity = em.getMetamodel().entity(type);
            assertThrows(IllegalArgumentException.class, () -> entity.getAttribute("room"));
            assertTrue(entity.getAttribute("bill").isAssociation());
            assertThrows(IllegalArgumentException.class, () -> entity.getAttribute("legacyRoomId"));
        }
        Map<Class<?>, List<String>> removed = Map.of(
                Registration.class, List.of("building", "floor", "room"),
                CheckInRecord.class, List.of("student", "room"),
                RoomCheckoutRequest.class, List.of("building", "floor", "room"),
                RoomTransferRequest.class, List.of("currentBuilding", "currentFloor", "currentRoom", "desiredBuilding", "desiredFloor", "desiredRoom"),
                ResidencyRecord.class, List.of("building", "floor", "room", "oldBuilding", "oldFloor", "oldRoom"));
        removed.forEach((type, fields) -> fields.forEach(field -> assertThrows(IllegalArgumentException.class,
                () -> em.getMetamodel().entity(type).getAttribute(field), type.getSimpleName() + "." + field)));
        long owningAssociations = em.getMetamodel().getEntities().stream()
                .flatMap(type -> java.util.Arrays.stream(type.getJavaType().getDeclaredFields()))
                .filter(field -> field.isAnnotationPresent(jakarta.persistence.ManyToOne.class)
                        || field.isAnnotationPresent(jakarta.persistence.OneToOne.class)
                        || field.isAnnotationPresent(jakarta.persistence.ManyToMany.class)
                        || field.isAnnotationPresent(jakarta.persistence.OneToMany.class))
                .filter(field -> !field.isAnnotationPresent(jakarta.persistence.OneToMany.class)
                        || field.getAnnotation(jakarta.persistence.OneToMany.class).mappedBy().isEmpty())
                .count();
        assertEquals(113, owningAssociations);
        var inventory = new java.util.ArrayList<Map<String, String>>();
        for (var entity : em.getMetamodel().getEntities()) {
            for (var field : entity.getJavaType().getDeclaredFields()) {
                if (!field.isAnnotationPresent(jakarta.persistence.ManyToOne.class)
                        && !field.isAnnotationPresent(jakarta.persistence.OneToOne.class)
                        && !field.isAnnotationPresent(jakarta.persistence.ManyToMany.class)
                        && !field.isAnnotationPresent(jakarta.persistence.OneToMany.class)) continue;
                if (field.isAnnotationPresent(jakarta.persistence.OneToMany.class)
                        && !field.getAnnotation(jakarta.persistence.OneToMany.class).mappedBy().isEmpty()) continue;
                var type = field.getGenericType() instanceof java.lang.reflect.ParameterizedType generic
                        ? ((Class<?>) generic.getActualTypeArguments()[0]).getSimpleName() : field.getType().getSimpleName();
                inventory.add(Map.of("entity", entity.getName(), "field", field.getName(), "target", type));
            }
        }
        inventory.sort(java.util.Comparator.comparing(row -> row.get("entity") + "." + row.get("field")));
        try (var input = getClass().getResourceAsStream("/entity-relation-target-associations.json")) {
            assertEquals(new tools.jackson.databind.ObjectMapper().readValue(input, List.class), inventory,
                    "Keep every approved relationship and add only the four primary processor roles");
        }
        Files.createDirectories(Path.of("target/entity-refactor"));
        new tools.jackson.databind.ObjectMapper().writerWithDefaultPrettyPrinter()
                .writeValue(Path.of("target/entity-refactor/final-associations.json").toFile(), inventory);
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
    void roomQueriesUseOnlyTheFloorForBuildingLocation() {
        Building first = building("A"), second = building("B");
        Floor floor = floor(first);
        Room room = room(floor);
        em.flush();

        var rooms = new JpaRepositoryFactory(em).getRepository(RoomRepository.class);
        var page = rooms.findAll((root, query, cb) -> cb.equal(root.get("floor").get("building").get("id"), first.getId()), PageRequest.of(0, 10));
        assertEquals(1, page.getTotalElements());
        assertTrue(Hibernate.isInitialized(page.getContent().getFirst().getFloor()));
        assertEquals(1, rooms.findByFloor_Building_Id(first.getId()).size());
        assertEquals(1, rooms.countByFloor_Building_Id(first.getId()));
        floor.setBuilding(second);

        em.flush();

        assertEquals(second.getId(), room.getBuilding().getId());
        em.clear();
        var fetched = rooms.findAll((root, query, cb) -> cb.conjunction(), PageRequest.of(0, 10)).getContent().getFirst();
        assertTrue(Hibernate.isInitialized(fetched.getFloor()));
        assertTrue(Hibernate.isInitialized(fetched.getBuilding()));
    }

    @Test
    void utilityChildrenPersistAndDeriveTheirRoomOnlyThroughTheBill() {
        Room room = room(floor(building("A")));
        RoomUtilityBill bill = bill(room);
        Student student = student();
        RoomUtilityReport report = report(bill, student);
        RoomUtilityViolation violation = violation(bill, student);
        RoomUtilityDisciplineProposal proposal = proposal(bill);
        em.flush();

        em.clear();
        var repos = new JpaRepositoryFactory(em);
        var loaded = repos.getRepository(RoomUtilityViolationRepository.class)
                .findByBill_Room_IdOrderByCreatedAtDesc(room.getId()).getFirst();
        assertEquals(room.getId(), loaded.roomId());
        assertEquals("historical-room", loaded.getRoomCode());
        assertTrue(Hibernate.isInitialized(loaded.getBill()));
        loaded.setRevokeReason("Updated without rewriting history");
        em.flush();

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

    @Test
    void historicalSnapshotsSurviveRoomHierarchyChanges() {
        var locations = new fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver(em);
        Building original = building("Original"), destination = building("Destination"), changed = building("Changed");
        Floor oldFloor = floor(original), newFloor = floor(destination);
        Room oldRoom = room(oldFloor), newRoom = room(newFloor);
        Student owner = student();
        Bed oldBed = bed(oldRoom), newBed = bed(newRoom);
        Registration registration = registration(owner, oldBed);
        var checkout = new RoomCheckoutRequest();
        checkout.setStudent(owner); checkout.setBuilding(original); checkout.setFloor(oldFloor); checkout.setBed(oldBed);
        checkout.setExpectedCheckoutDate(java.time.LocalDate.now()); checkout.setReason("Test checkout");
        em.persist(checkout);
        var transfer = new RoomTransferRequest(); transfer.setStudent(owner);
        transfer.setCurrentBuilding(original); transfer.setCurrentFloor(oldFloor); transfer.setCurrentBed(oldBed);
        transfer.setDesiredBuilding(destination); transfer.setDesiredFloor(newFloor); transfer.setDesiredBed(newBed);
        transfer.setReason("Test transfer"); transfer.setPriceDifferenceAmount(new BigDecimal("120.50")); em.persist(transfer);
        var residency = residencyService().recordRoomTransfer(owner.getId(), transfer.getId(), original, oldFloor,
                oldRoom, oldBed, destination, newFloor, newRoom, newBed);
        em.flush();
        oldRoom.setFloor(floor(changed)); newRoom.setFloor(floor(changed)); em.flush(); em.clear();
        var loaded = em.find(Registration.class, registration.getId());
        var response = fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse.from(locations, loaded);
        assertEquals(original.getId(), response.buildingId()); assertEquals("Original", response.buildingName());
        assertEquals(oldFloor.getId(), response.floorId()); assertEquals(oldRoom.getId(), response.roomId());
        assertEquals(changed.getId(), loaded.getRoom().getBuilding().getId());
        assertEquals(original.getId(), column("registrations", "building_id", loaded.getId()));

        var loadedCheckout = em.find(RoomCheckoutRequest.class, checkout.getId());
        var checkoutResponse = fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse.from(
                locations, loadedCheckout, List.of(), List.of(), List.of(), List.of(), null);
        assertEquals("Original", checkoutResponse.building()); assertEquals(oldRoom.getCode(), checkoutResponse.room());

        var loadedTransfer = em.find(RoomTransferRequest.class, transfer.getId());
        var transferResponse = fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse.from(
                locations, loadedTransfer, List.of(), List.of(), List.of(), List.of(), null, null);
        assertEquals(new BigDecimal("120.50"), transferResponse.priceDifferenceAmount());
        assertEquals(original.getId(), loadedTransfer.getCurrentLocationSnapshot().getBuildingId());
        assertEquals(destination.getId(), loadedTransfer.getDesiredLocationSnapshot().getBuildingId());

        var history = em.find(ResidencyRecord.class, residency.getId());
        var historyResponse = fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse.from(locations, history);
        assertEquals("Destination", historyResponse.buildingName()); assertEquals("Original", historyResponse.oldBuildingName());


        // Updating status/notes must keep the original location and continue writing rollback columns.
        loaded.setProcessedNote("History retained"); loadedCheckout.setStudentNote("History retained");
        loadedTransfer.setProcessedNote("History retained"); history.setEndedReason("History retained"); em.flush();
        assertEquals(original.getId(), column("registrations", "building_id", loaded.getId()));
        assertEquals(original.getId(), column("room_checkout_requests", "building_id", checkout.getId()));
        assertEquals(destination.getId(), column("room_transfer_requests", "desired_building_id", transfer.getId()));
        assertEquals(original.getId(), column("residency_records", "old_building_id", history.getId()));
        assertEquals("Original", em.createQuery("select r.historicalBuildingName from Registration r where r.id=:id", String.class)
                .setParameter("id", loaded.getId()).getSingleResult());
    }

    @Test
    void checkInUsesRegistrationOwnerAfterBedOccupantChangesAndTransferIsIdempotent() {
        Room original = room(floor(building("A"))), destination = room(floor(building("B")));
        Student owner = student(), replacement = student();
        Bed oldBed = bed(original), newBed = bed(destination); oldBed.setStudent(owner);
        Registration registration = registration(owner, oldBed);
        var records = new JpaRepositoryFactory(em).getRepository(CheckInRecordRepository.class);
        var factory = checkInFactory();
        CheckInRecord checkIn = factory.createForApprovedRegistration(registration); em.flush();
        oldBed.setStudent(replacement); em.flush(); em.clear();
        checkIn = em.find(CheckInRecord.class, checkIn.getId());
        assertEquals(owner.getId(), checkIn.studentId()); assertEquals(original.getId(), checkIn.getRoom().getId());


        assertEquals(1, records.findByRegistration_Student_IdAndStatus(owner.getId(), CheckInStatus.PENDING).size());
        assertTrue(records.findByRegistration_Student_IdAndStatus(replacement.getId(), CheckInStatus.PENDING).isEmpty());
        assertTrue(records.findFirstByRegistration_Student_IdAndBed_Room_IdOrderByCreatedAtDesc(owner.getId(), original.getId()).isPresent());
        RoomTransferRequest transfer = new RoomTransferRequest(); transfer.setStudent(em.getReference(Student.class, owner.getId()));
        transfer.setDesiredBuilding(destination.getBuilding()); transfer.setDesiredFloor(destination.getFloor());
        transfer.setDesiredBed(em.getReference(Bed.class, newBed.getId())); transfer.setReason("Test"); em.persist(transfer); em.flush();
        var after = factory.createForRoomTransfer(transfer); em.flush();
        assertEquals(after.getId(), factory.createForRoomTransfer(transfer).getId());
        assertEquals(owner.getId(), after.studentId()); assertEquals(destination.getId(), after.getRoom().getId());
        assertEquals(registration.getId(), after.getRegistration().getId());

        var resolver = new fit.se.smartdormitorymanagementsystemserver.service.StudentResidencyResolver(em);
        assertEquals("awaiting_check_in", resolver.resolve(List.of(em.find(Student.class, owner.getId()))).get(owner.getId()));
        var studentRepo = new JpaRepositoryFactory(em).getRepository(StudentRepository.class);
        assertEquals(1, studentRepo.findAll(resolver.filter("awaiting_check_in")).size());
    }

    @Test
    void residencyLifecycleRetainsTermsAndMoneyAndHandlesOptionalOldLocations() {
        var first = bed(room(floor(building("A")))); var second = bed(room(floor(building("B"))));
        var student = student(); var registration = registration(student, first);
        registration.setPricingPeriod(PricingPeriod.values()[0]); registration.setPaidAt(java.time.OffsetDateTime.now());
        registration.setMonthlyPrice(new BigDecimal("400000")); em.flush();
        var service = residencyService();
        var start = service.recordNewStay(student.getId(), registration.getId(), first.getRoom().getBuilding(), first.getRoom().getFloor(), first.getRoom(), first);
        em.flush();
        start.setEffectiveDate(java.time.OffsetDateTime.now().minusMinutes(2)); em.flush();
        var move = service.recordRoomTransfer(student.getId(), null, first.getRoom().getBuilding(), first.getRoom().getFloor(), first.getRoom(), first,
                second.getRoom().getBuilding(), second.getRoom().getFloor(), second.getRoom(), second);
        assertEquals(start.getExpectedEndDate(), move.getExpectedEndDate()); assertEquals(start.getPricingPeriod(), move.getPricingPeriod());
        assertEquals(second.getRoom().getPrice(), move.getMonthlyPrice()); em.flush();
        move.setEffectiveDate(java.time.OffsetDateTime.now().minusMinutes(1)); em.flush();
        var end = service.recordCheckout(student.getId(), null, second.getRoom().getBuilding(), second.getRoom().getFloor(), second.getRoom(), second, "Finished"); em.flush();
        assertEquals(move.getExpectedEndDate(), end.getExpectedEndDate()); assertEquals(move.getMonthlyPrice(), end.getMonthlyPrice());
        assertTrue(service.findCurrent(student.getId()).isEmpty());
        assertEquals(3, service.getRecords(0, 10, student.getId(), null, null).totalElements());
        var nullRecord = new ResidencyRecord(); nullRecord.setStudent(student); nullRecord.setRecordType(ResidencyRecordType.NEW); em.persist(nullRecord); em.flush(); em.clear();
        var dto = fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse.from(
                new fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver(em), em.find(ResidencyRecord.class, nullRecord.getId()));
        assertNull(dto.buildingId()); assertNull(dto.floorId()); assertNull(dto.roomId()); assertNull(dto.oldBuildingName());
    }

    @Test
    void bedRoomIsImmutableAndSnapshotNamesArePrefetchedPerPage() {
        Room first = room(floor(building("A"))), other = room(floor(building("B")));
        Bed bed = bed(first);
        assertThrows(IllegalStateException.class, () -> bed.setRoom(other));
        assertThrows(IllegalStateException.class, () -> bed.setRoom(null));
        bed.setRoom(first); em.flush();
        var snapshots = java.util.stream.IntStream.range(0, 20).mapToObj(i ->
                new fit.se.smartdormitorymanagementsystemserver.models.embeddable.LocationSnapshot(first.getBuilding().getId(), first.getFloor().getId())).toList();
        em.clear();
        var stats = factory.getObject().unwrap(org.hibernate.SessionFactory.class).getStatistics(); stats.clear();
        var locations = new fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver(em);
        locations.prefetch(snapshots);
        snapshots.forEach(snapshot -> { assertEquals("A", locations.building(snapshot).getName()); assertNotNull(locations.floor(snapshot).getName()); });
        assertEquals(2, stats.getPrepareStatementCount());
    }

    private Bed bed(Room room) {
        var bed = new Bed(); bed.setCode("B-" + UUID.randomUUID().toString().substring(0, 8)); bed.setRoom(room); em.persist(bed); return bed;
    }

    private Registration registration(Student owner, Bed bed) {
        var registration = new Registration(); registration.setStudent(owner); registration.setBed(bed);
        registration.setBuilding(bed.getRoom().getBuilding()); registration.setFloor(bed.getRoom().getFloor());
        registration.setTotalAmount(new BigDecimal("2400000.00")); registration.setStatus(RegistrationStatus.PAID); em.persist(registration); return registration;
    }

    private fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService residencyService() {
        var repos = new JpaRepositoryFactory(em);
        return new fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService(
                new fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver(em), new EntityReferenceResolver(em),
                repos.getRepository(ResidencyRecordRepository.class), repos.getRepository(StudentRepository.class), repos.getRepository(RegistrationRepository.class));
    }

    private fit.se.smartdormitorymanagementsystemserver.service.CheckInRecordFactory checkInFactory() {
        var repos = new JpaRepositoryFactory(em);
        return new fit.se.smartdormitorymanagementsystemserver.service.CheckInRecordFactory(new EntityReferenceResolver(em),
                repos.getRepository(CheckInRecordRepository.class), repos.getRepository(CheckInAssetEvaluationRepository.class),
                repos.getRepository(AssetRepository.class), repos.getRepository(RegistrationRepository.class), repos.getRepository(RegistrationCampaignAudienceRepository.class));
    }

    @Test
    void registrationAndCheckInHttpKeepJsonOwnershipAndPermissions() throws Exception {
        Student owner = student(), nextOccupant = student();
        Bed bed = bed(room(floor(building("A"))));
        Registration registration = registration(owner, bed);
        var checkIn = checkInFactory().createForApprovedRegistration(registration); em.flush();
        bed.setStudent(nextOccupant); em.flush(); em.clear();
        var current = mock(CurrentUserService.class);
        when(current.getCurrentUser()).thenReturn(em.find(Student.class, owner.getId()));
        when(current.getCurrentStudent()).thenReturn(em.find(Student.class, owner.getId()));
        var registrations = testService(fit.se.smartdormitorymanagementsystemserver.service.RegistrationService.class, Map.of(CurrentUserService.class, current));
        var api = api(new fit.se.smartdormitorymanagementsystemserver.controller.RegistrationController(registrations));
        authenticate("ROLE_ADMIN");
        api.perform(post("/management/registrations/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"" + registration.getId() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(owner.getId()))
                .andExpect(jsonPath("$.buildingName").value("A")).andExpect(jsonPath("$.roomId").value(bed.getRoom().getId()))
                .andExpect(jsonPath("$.totalAmount").value(2400000.00)).andExpect(jsonPath("$.status").value("paid"));
        api.perform(post("/management/registrations/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"missing\"}"))
                .andExpect(status().isNotFound());
        authenticate("ROLE_STUDENT");
        api.perform(post("/management/registrations/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"" + registration.getId() + "\"}"))
                .andExpect(status().isForbidden());
        var service = testService(fit.se.smartdormitorymanagementsystemserver.service.CheckInService.class, Map.of(CurrentUserService.class, current));
        var checkInApi = api(new fit.se.smartdormitorymanagementsystemserver.controller.CheckInController(service));
        authenticate("ROLE_STUDENT", "nhan_phong.xem");
        checkInApi.perform(post("/student/check-in"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(owner.getId()))
                .andExpect(jsonPath("$.registrationId").value(registration.getId()))
                .andExpect(jsonPath("$.roomId").value(bed.getRoom().getId()))
                .andExpect(jsonPath("$.status").value("pending"));
        when(current.getCurrentStudent()).thenReturn(em.find(Student.class, nextOccupant.getId()));
        checkInApi.perform(post("/student/check-in")).andExpect(status().isNotFound());
        checkInApi.perform(post("/student/check-in/" + checkIn.getId() + "/submit").contentType(MediaType.APPLICATION_JSON).content("{\"hasSignature\":true}"))
                .andExpect(status().isNotFound());
        authenticate("ROLE_STUDENT");
        checkInApi.perform(post("/student/check-in")).andExpect(status().isForbidden());
    }

    @Test
    void transferCheckoutAndResidencyHttpRetainLocationsMoneyFiltersAndPermissions() throws Exception {
        Student owner = student(); Bed original = bed(room(floor(building("A")))), desired = bed(room(floor(building("B"))));
        var transfer = new RoomTransferRequest(); transfer.setStudent(owner); transfer.setCurrentBuilding(original.getRoom().getBuilding());
        transfer.setCurrentFloor(original.getRoom().getFloor()); transfer.setCurrentBed(original);
        transfer.setDesiredBuilding(desired.getRoom().getBuilding()); transfer.setDesiredFloor(desired.getRoom().getFloor()); transfer.setDesiredBed(desired);
        transfer.setReason("Test"); transfer.setPriceDifferenceAmount(new BigDecimal("500.50")); transfer.setRefundAmount(new BigDecimal("100.25")); em.persist(transfer);
        var checkout = new RoomCheckoutRequest(); checkout.setStudent(owner); checkout.setBed(original);
        checkout.setBuilding(original.getRoom().getBuilding()); checkout.setFloor(original.getRoom().getFloor());
        checkout.setExpectedCheckoutDate(java.time.LocalDate.now().plusDays(10)); checkout.setReason("Test");
        checkout.setOutstandingDebt(new BigDecimal("25.25")); checkout.setRefundPayoutAmount(new BigDecimal("75.00")); em.persist(checkout);
        residencyService().recordNewStay(owner.getId(), null, original.getRoom().getBuilding(), original.getRoom().getFloor(), original.getRoom(), original);
        em.flush();
        String originalBuildingId = original.getRoom().getBuilding().getId();
        original.getRoom().setFloor(floor(building("Changed"))); em.flush(); em.clear();
        var current = mock(CurrentUserService.class); when(current.getCurrentUser()).thenReturn(em.find(Student.class, owner.getId()));
        var transfers = testService(fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService.class, Map.of(CurrentUserService.class, current));
        var transferApi = api(new fit.se.smartdormitorymanagementsystemserver.controller.RoomTransferRequestController(transfers));
        authenticate("ROLE_ADMIN");
        transferApi.perform(post("/management/room-transfer-requests/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"" + transfer.getId() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentLocation.building").value("A"))
                .andExpect(jsonPath("$.desiredLocation.building").value("B"))
                .andExpect(jsonPath("$.priceDifferenceAmount").value(500.50)).andExpect(jsonPath("$.refundAmount").value(100.25));
        transferApi.perform(post("/management/room-transfer-requests/search").contentType(MediaType.APPLICATION_JSON).content("{\"currentBuilding\":\"" + originalBuildingId + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        transferApi.perform(post("/management/room-transfer-requests/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"missing\"}"))
                .andExpect(status().isNotFound());
        var checkouts = testService(fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService.class, Map.of(CurrentUserService.class, current));
        var checkoutApi = api(new fit.se.smartdormitorymanagementsystemserver.controller.RoomCheckoutRequestController(checkouts));
        checkoutApi.perform(post("/management/room-checkout-requests/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"" + checkout.getId() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.building").value("A"))
                .andExpect(jsonPath("$.outstandingDebt").value(25.25)).andExpect(jsonPath("$.refundPayoutAmount").value(75.00));
        checkoutApi.perform(post("/management/room-checkout-requests/search").contentType(MediaType.APPLICATION_JSON).content("{\"building\":\"" + originalBuildingId + "\",\"room\":\"" + original.getRoom().getId() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        var residencyApi = api(new fit.se.smartdormitorymanagementsystemserver.controller.ResidencyRecordController(residencyService()));
        residencyApi.perform(post("/management/residency-records/search").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].buildingName").value("A"));
        authenticate("ROLE_STUDENT");
        transferApi.perform(post("/management/room-transfer-requests/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"" + transfer.getId() + "\"}"))
                .andExpect(status().isForbidden());
        checkoutApi.perform(post("/management/room-checkout-requests/detail").contentType(MediaType.APPLICATION_JSON).content("{\"id\":\"" + checkout.getId() + "\"}"))
                .andExpect(status().isForbidden());
        residencyApi.perform(post("/management/residency-records/search").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void aiQueriesKeepHistoricalBuildingAndUseRegistrationOwnerForCheckIns() {
        Student owner = student(), other = student(); Bed bed = bed(room(floor(building("Historical"))));
        var registration = registration(owner, bed); checkInFactory().createForApprovedRegistration(registration); em.flush();
        bed.setStudent(other); bed.getRoom().setFloor(floor(building("Current"))); em.flush(); em.clear();
        var registry = new ChatAiQueryableRegistry(new JpaRepositoryFactory(em).getRepository(ChatAiConfigurationRepository.class));
        var validator = new fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryValidator(registry, new tools.jackson.databind.ObjectMapper());
        var executor = new fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQueryExecutor(em, validator);
        var admin = new fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller("admin", UserRole.ADMIN, java.util.Set.of());
        var query = fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.list("registrations", List.of(
                new fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter("building", "eq", "Historical")));
        var result = executor.execute(query, admin);
        assertEquals(1, result.total()); assertEquals("Historical", result.rows().getFirst().get("building"));
        var checkIns = fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.list("check_ins", List.of());
        var caller = new fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller(owner.getId(), UserRole.STUDENT, java.util.Set.of("nhan_phong.xem"));
        assertEquals(1, executor.execute(checkIns, caller).total());
        var otherCaller = new fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller(other.getId(), UserRole.STUDENT, java.util.Set.of("nhan_phong.xem"));
        assertEquals(0, executor.execute(checkIns, otherCaller).total());
    }

    /** Real JPA dependencies and services under test; mock only unrelated services and external side effects. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private <T> T testService(Class<T> type, Map<Class<?>, Object> overrides) throws Exception {
        var constructor = type.getConstructors()[0];
        var repos = new JpaRepositoryFactory(em);
        Object[] args = java.util.Arrays.stream(constructor.getParameterTypes()).map(dependency -> {
            if (overrides.containsKey(dependency)) return overrides.get(dependency);
            if (JpaRepository.class.isAssignableFrom(dependency)) return repos.getRepository((Class) dependency);
            if (dependency == fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver.class)
                return new fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver(em);
            if (dependency == EntityReferenceResolver.class) return new EntityReferenceResolver(em);
            if (dependency == String.class) return "24h";
            if (dependency == long.class) return 3L;
            return mock(dependency);
        }).toArray();
        return (T) constructor.newInstance(args);
    }

    private MockMvc roomApi() {
        var repos = new JpaRepositoryFactory(em);
        return api(new RoomController(new RoomService(new EntityReferenceResolver(em), repos.getRepository(RoomRepository.class),
                repos.getRepository(BuildingRepository.class), repos.getRepository(FloorRepository.class),
                repos.getRepository(BedRepository.class), repos.getRepository(StudentRepository.class),
                repos.getRepository(IotDeviceRepository.class), repos.getRepository(IotIncidentRepository.class))));
    }

    @Test
    void iotStartupAddsMissingDefaultsWithoutOverwritingRegisteredDevices() throws Exception {
        var room = room(floor(building("A"))); room.setCode("A101");
        var existing = new IotDevice(); existing.setDeviceId("ESP32_IOT_01"); existing.setName("Custom meter");
        existing.setRoomCode("A101"); existing.setFirmwareVersion("custom-firmware"); existing.setIpAddress("10.0.0.8");
        existing.setPhysicalInstalled(false); existing.setStatus(IotDeviceStatus.OFFLINE);
        var lastPing = java.time.OffsetDateTime.parse("2026-01-01T00:00:00Z"); existing.setLastPingAt(lastPing);
        em.persist(existing); em.flush();
        var service = testService(fit.se.smartdormitorymanagementsystemserver.service.IotDeviceService.class, Map.of());
        service.seedInitialDevicesIfEmpty(); em.flush();
        service.seedInitialDevicesIfEmpty(); em.flush(); em.clear();
        var devices = new JpaRepositoryFactory(em).getRepository(IotDeviceRepository.class);
        assertEquals(30, devices.count());
        var loaded = devices.findByDeviceId("ESP32_IOT_01").orElseThrow();
        assertEquals(existing.getId(), loaded.getId()); assertEquals("Custom meter", loaded.getName());
        assertEquals("custom-firmware", loaded.getFirmwareVersion()); assertEquals("10.0.0.8", loaded.getIpAddress());
        assertFalse(loaded.isPhysicalInstalled()); assertEquals(IotDeviceStatus.OFFLINE, loaded.getStatus());
        assertEquals(lastPing.toInstant(), loaded.getLastPingAt().toInstant()); assertEquals(room.getId(), loaded.roomId());
        assertEquals(30, service.getDevices(0, 50, null, null, null).totalElements());
    }

    @Test
    void processorRelationsAreOptionalLazyAndDoNotCascadeUserLifecycle() throws Exception {
        for (var type : List.of(Registration.class, RoomTransferRequest.class, RoomCheckoutRequest.class, SupportMaintenanceRequest.class)) {
            var field = type.getDeclaredField("processedByUser");
            var relation = field.getAnnotation(jakarta.persistence.ManyToOne.class);
            assertNotNull(relation); assertEquals(User.class, field.getType());
            assertTrue(relation.optional()); assertEquals(jakarta.persistence.FetchType.LAZY, relation.fetch());
            assertEquals(0, relation.cascade().length);
            assertEquals("processed_by_user_id", field.getAnnotation(jakarta.persistence.JoinColumn.class).name());
            assertThrows(NoSuchMethodException.class, () -> type.getDeclaredMethod("setProcessedByUser", User.class));
            assertThrows(NoSuchMethodException.class, () -> type.getDeclaredMethod("setProcessedBy", String.class));
        }
    }

    @Test
    void everyInverseRelationshipPointsToAnExistingOwningAssociation() throws Exception {
        int inverses = 0;
        for (var entity : em.getMetamodel().getEntities()) {
            for (var field : entity.getJavaType().getDeclaredFields()) {
                String mappedBy = field.isAnnotationPresent(jakarta.persistence.OneToMany.class)
                        ? field.getAnnotation(jakarta.persistence.OneToMany.class).mappedBy()
                        : field.isAnnotationPresent(jakarta.persistence.ManyToMany.class)
                        ? field.getAnnotation(jakarta.persistence.ManyToMany.class).mappedBy() : "";
                if (mappedBy.isEmpty()) continue;
                var target = (Class<?>) ((java.lang.reflect.ParameterizedType) field.getGenericType()).getActualTypeArguments()[0];
                var owner = em.getMetamodel().entity(target).getAttribute(mappedBy);
                assertTrue(owner.isAssociation(), entity.getName() + "." + field.getName());
                assertTrue(owner.getJavaType().isAssignableFrom(entity.getJavaType()), mappedBy);
                inverses++;
            }
        }
        assertEquals(10, inverses);
    }

    @Test
    void processingKeepsStableUserIdentityUsernameHistoryAndLegacyNullability() {
        Student owner = student(); Employee staff = employee();
        Bed current = bed(room(floor(building("A")))), desired = bed(room(floor(building("B"))));
        var registration = registration(owner, current);
        var transfer = transfer(owner, current, desired); var checkout = checkout(owner, current); var maintenance = maintenance(owner, current.getRoom());
        String originalUsername = staff.getUsername();
        registration.recordProcessing(staff); transfer.recordProcessing(staff); checkout.recordProcessing(staff); maintenance.recordProcessing(staff); em.flush();
        staff.setUsername("renamed-" + UUID.randomUUID()); staff.setActive(false); staff.setDeletedAt(java.time.OffsetDateTime.now()); em.flush(); em.clear();
        var loaded = em.find(Registration.class, registration.getId());
        assertFalse(Hibernate.isInitialized(loaded.getProcessedByUser()));
        loaded.toString(); assertFalse(Hibernate.isInitialized(loaded.getProcessedByUser()));
        assertEquals(staff.getId(), loaded.getProcessedByUser().getId()); assertEquals(originalUsername, loaded.getProcessedBy());
        var loadedTransfer = em.find(RoomTransferRequest.class, transfer.getId());
        var loadedCheckout = em.find(RoomCheckoutRequest.class, checkout.getId());
        var loadedMaintenance = em.find(SupportMaintenanceRequest.class, maintenance.getId());
        assertEquals(staff.getId(), loadedTransfer.getProcessedByUser().getId()); assertEquals(originalUsername, loadedTransfer.getProcessedBy());
        assertEquals(staff.getId(), loadedCheckout.getProcessedByUser().getId()); assertEquals(originalUsername, loadedCheckout.getProcessedBy());
        assertEquals(staff.getId(), loadedMaintenance.getProcessedByUser().getId()); assertEquals(originalUsername, loadedMaintenance.getProcessedBy());
        assertEquals(1L, em.createQuery("select count(r) from RoomTransferRequest r where r.processedByUser.id=:actor", Long.class)
                .setParameter("actor", staff.getId()).getSingleResult());
        for (var type : List.of(Registration.class, RoomTransferRequest.class, RoomCheckoutRequest.class, SupportMaintenanceRequest.class)) {
            assertThrows(IllegalArgumentException.class, () -> {
                try { type.getMethod("recordProcessing", User.class).invoke(type.getConstructor().newInstance(), owner); }
                catch (java.lang.reflect.InvocationTargetException failure) { throw (IllegalArgumentException) failure.getCause(); }
            });
        }
        // Existing username-only rows must remain readable without guessing who owned that username.
        var legacy = registration(em.find(Student.class, owner.getId()), em.find(Bed.class, current.getId())); em.flush();
        em.createNativeQuery("update registrations set processed_by='legacy-name' where id=:id").setParameter("id", legacy.getId()).executeUpdate();
        em.clear(); legacy = em.find(Registration.class, legacy.getId());
        assertNull(legacy.getProcessedByUser()); assertEquals("legacy-name", legacy.getProcessedBy());
        em.remove(loadedMaintenance = em.find(SupportMaintenanceRequest.class, maintenance.getId())); em.flush();
        assertNotNull(em.find(User.class, staff.getId()), "Deleting a request must never delete its processor account");
    }

    @Test
    void staffAndAdminProcessAllFourRequestApisWithoutChangingJson() throws Exception {
        Employee staff = employee(); User admin = admin(); Student owner = student();
        Bed first = bed(room(floor(building("A")))), second = bed(room(floor(building("B"))));
        var registration = registration(owner, first); var transfer = transfer(owner, first, second);
        var checkout = checkout(owner, first); var maintenance = maintenance(owner, first.getRoom()); em.flush();
        var current = mock(CurrentUserService.class); when(current.getCurrentUser()).thenReturn(staff);
        var registrationApi = api(new fit.se.smartdormitorymanagementsystemserver.controller.RegistrationController(
                testService(fit.se.smartdormitorymanagementsystemserver.service.RegistrationService.class, Map.of(CurrentUserService.class, current))));
        var transferApi = api(new fit.se.smartdormitorymanagementsystemserver.controller.RoomTransferRequestController(
                testService(fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService.class, Map.of(CurrentUserService.class, current))));
        var checkoutApi = api(new fit.se.smartdormitorymanagementsystemserver.controller.RoomCheckoutRequestController(
                testService(fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService.class, Map.of(CurrentUserService.class, current))));
        var maintenanceApi = api(new fit.se.smartdormitorymanagementsystemserver.controller.SupportMaintenanceRequestController(
                testService(fit.se.smartdormitorymanagementsystemserver.service.SupportMaintenanceRequestService.class, Map.of(CurrentUserService.class, current))));
        authenticate("ROLE_EMPLOYEE", "dang_ky.xu_ly", "chuyen_phong.xu_ly", "tra_phong.xu_ly", "bao_tri.xu_ly");
        var endpoints = List.of("/management/registrations/" + registration.getId() + "/reject",
                "/management/room-transfer-requests/" + transfer.getId() + "/reject",
                "/management/room-checkout-requests/" + checkout.getId() + "/reject",
                "/management/maintenance-requests/" + maintenance.getId() + "/reject");
        var apis = List.of(registrationApi, transferApi, checkoutApi, maintenanceApi);
        for (int i=0; i<apis.size(); i++) {
            apis.get(i).perform(put(endpoints.get(i)).contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Test rejection\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.processedBy").value(staff.getUsername()))
                    .andExpect(jsonPath("$.status").value("rejected")).andExpect(jsonPath("$.processedByUser").doesNotExist());
        }
        em.flush(); em.clear();
        assertEquals(staff.getId(), em.find(Registration.class, registration.getId()).getProcessedByUser().getId());
        assertEquals(staff.getId(), em.find(RoomTransferRequest.class, transfer.getId()).getProcessedByUser().getId());
        assertEquals(staff.getId(), em.find(RoomCheckoutRequest.class, checkout.getId()).getProcessedByUser().getId());
        assertEquals(staff.getId(), em.find(SupportMaintenanceRequest.class, maintenance.getId()).getProcessedByUser().getId());
        when(current.getCurrentUser()).thenReturn(admin);
        var pending = maintenance(em.find(Student.class, owner.getId()), em.find(Room.class, first.getRoom().getId())); em.flush();
        authenticate("ROLE_ADMIN");
        maintenanceApi.perform(put("/management/maintenance-requests/" + pending.getId() + "/receive").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.processedBy").value(admin.getUsername()))
                .andExpect(jsonPath("$.status").value("received")); em.flush();
        assertEquals(admin.getId(), pending.getProcessedByUser().getId());
        authenticate("ROLE_EMPLOYEE", "bao_tri.xem");
        maintenanceApi.perform(put("/management/maintenance-requests/" + pending.getId() + "/reject").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        authenticate("ROLE_STUDENT");
        for (int i=0; i<apis.size(); i++) {
            apis.get(i).perform(put(endpoints.get(i)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());
        }
        authenticate("ROLE_ADMIN");
        maintenanceApi.perform(put("/management/maintenance-requests/missing/reject").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void verifiedSepayApprovalRecordsAutomationWithoutInventingAUser() throws Exception {
        var owner = student(); var bed = bed(room(floor(building("A")))); var registration = registration(owner, bed);
        registration.setStatus(RegistrationStatus.PENDING_PAYMENT); bed.setStudent(owner); bed.setStatus(BedStatus.RESERVED);
        var attempt = new RegistrationPaymentAttempt(); attempt.setRegistration(registration); attempt.setPaymentCode("TEST-" + UUID.randomUUID().toString().substring(0,8));
        attempt.setAmountVnd(2400000); attempt.setQrExpiresAt(java.time.OffsetDateTime.now().plusMinutes(30));
        attempt.setPaidAt(java.time.OffsetDateTime.now()); attempt.setStatus(PaymentAttemptStatus.PAID); em.persist(attempt); em.flush();
        var service = testService(fit.se.smartdormitorymanagementsystemserver.service.RegistrationService.class, Map.of(
                fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService.class, residencyService(),
                fit.se.smartdormitorymanagementsystemserver.service.CheckInRecordFactory.class, checkInFactory()));
        service.confirmPaidBySepay(registration, attempt, 101L); em.flush(); em.clear();
        var loaded = em.find(Registration.class, registration.getId());
        assertEquals("sepay", loaded.getProcessedBy()); assertNull(loaded.getProcessedByUser());
        assertEquals(RegistrationStatus.APPROVED, loaded.getStatus()); assertEquals(new BigDecimal("2400000.00"), loaded.getTotalAmount());
    }

    private Employee employee() {
        var employee = new Employee(); employee.setUsername("staff-" + UUID.randomUUID()); employee.setFullName("Test employee");
        employee.setPasswordHash("test-only"); employee.setRole(UserRole.EMPLOYEE); employee.setEmployeeCode("NV-" + UUID.randomUUID().toString().substring(0,8));
        employee.setPosition("Manager"); em.persist(employee); return employee;
    }

    private User admin() {
        var admin = new User(); admin.setUsername("admin-" + UUID.randomUUID()); admin.setFullName("Test admin");
        admin.setPasswordHash("test-only"); admin.setRole(UserRole.ADMIN); em.persist(admin); return admin;
    }

    private RoomTransferRequest transfer(Student owner, Bed first, Bed second) {
        var transfer = new RoomTransferRequest(); transfer.setStudent(owner); transfer.setCurrentBed(first);
        transfer.setCurrentBuilding(first.getRoom().getBuilding()); transfer.setCurrentFloor(first.getRoom().getFloor());
        transfer.setDesiredBed(second); transfer.setDesiredBuilding(second.getRoom().getBuilding()); transfer.setDesiredFloor(second.getRoom().getFloor());
        transfer.setReason("Test transfer"); em.persist(transfer); return transfer;
    }

    private RoomCheckoutRequest checkout(Student owner, Bed bed) {
        var checkout = new RoomCheckoutRequest(); checkout.setStudent(owner); checkout.setBed(bed);
        checkout.setBuilding(bed.getRoom().getBuilding()); checkout.setFloor(bed.getRoom().getFloor());
        checkout.setReason("Test checkout"); checkout.setExpectedCheckoutDate(java.time.LocalDate.now().plusDays(10)); em.persist(checkout); return checkout;
    }

    private SupportMaintenanceRequest maintenance(Student owner, Room room) {
        var maintenance = new SupportMaintenanceRequest(); maintenance.setStudent(owner); maintenance.setBuilding(room.getBuilding()); maintenance.setRoom(room);
        maintenance.setTitle("Test maintenance"); maintenance.setDescription("Test description"); maintenance.setIssueLocation(IssueLocation.ROOM);
        maintenance.setIssueType(SupportMaintenanceIssueType.OTHER); maintenance.setPriority(SupportMaintenancePriority.values()[0]);
        em.persist(maintenance); return maintenance;
    }

    @Test
    @SuppressWarnings("unchecked")
    void responseFieldNamesStillMatchTheMainBranchContract() throws Exception {
        try (var input = getClass().getResourceAsStream("/entity-relation-api-contract.json")) {
            var contracts = (Map<String, List<String>>) new tools.jackson.databind.ObjectMapper().readValue(input, Map.class);
            for (var contract : contracts.entrySet()) {
                var components = Class.forName(contract.getKey()).getRecordComponents();
                assertEquals(contract.getValue(), java.util.Arrays.stream(components).map(java.lang.reflect.RecordComponent::getName).toList());
            }
        }
    }

    @Test
    void approvalCheckInTransferAndCheckoutCompleteUsingTheSimplifiedModel() throws Exception {
        Student student = student(); Bed first = bed(room(floor(building("A")))), second = bed(room(floor(building("B"))));
        Registration registration = registration(student, first); registration.setPricingPeriod(PricingPeriod.values()[0]);
        first.setStudent(student); first.setStatus(BedStatus.RESERVED); em.flush();
        var processor = employee();
        var current = mock(CurrentUserService.class); when(current.getCurrentUser()).thenReturn(processor); when(current.getCurrentStudent()).thenReturn(student);
        var records = residencyService(); var factory = checkInFactory();
        var utilities = mock(RoomUtilityService.class); when(utilities.canDepart(anyString(), anyString())).thenReturn(true);
        Map<Class<?>, Object> dependencies = Map.of(CurrentUserService.class, current,
                fit.se.smartdormitorymanagementsystemserver.service.ResidencyRecordService.class, records,
                fit.se.smartdormitorymanagementsystemserver.service.CheckInRecordFactory.class, factory,
                RoomUtilityService.class, utilities);
        var registrationService = testService(fit.se.smartdormitorymanagementsystemserver.service.RegistrationService.class, dependencies);
        assertEquals("approved", registrationService.approve(registration.getId(), "Test approval").status()); em.flush();
        assertEquals(processor.getId(), registration.getProcessedByUser().getId());
        var repos = new JpaRepositoryFactory(em);
        var checkIns = repos.getRepository(CheckInRecordRepository.class);
        var checkIn = checkIns.findFirstByRegistration_Student_IdAndStatusOrderByCreatedAtDesc(student.getId(), CheckInStatus.PENDING).orElseThrow();
        var checkInService = testService(fit.se.smartdormitorymanagementsystemserver.service.CheckInService.class, dependencies);
        checkInService.submit(checkIn.getId(), new fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInSubmitRequest(true)); em.flush();
        assertEquals(CheckInStatus.COMPLETED, checkIn.getStatus()); assertEquals(BedStatus.OCCUPIED, first.getStatus());
        assertEquals(first.getRoom().getCode(), student.getRoomNumber());
        var transfer = new RoomTransferRequest(); transfer.setStudent(student); transfer.setCurrentBed(first);
        transfer.setCurrentBuilding(first.getRoom().getBuilding()); transfer.setCurrentFloor(first.getRoom().getFloor());
        transfer.setDesiredBed(second); transfer.setDesiredBuilding(second.getRoom().getBuilding()); transfer.setDesiredFloor(second.getRoom().getFloor());
        transfer.setReason("Test transfer"); transfer.setStatus(RoomTransferStatus.INSPECTED); em.persist(transfer); em.flush();
        var transfers = testService(fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService.class, dependencies);
        org.springframework.test.util.ReflectionTestUtils.setField(transfers, "roomUtilities", utilities);
        assertEquals("approved", transfers.approve(transfer.getId(), null).status()); em.flush();
        assertEquals(processor.getId(), transfer.getProcessedByUser().getId());
        assertEquals(BedStatus.AVAILABLE, first.getStatus()); assertNull(first.getStudent());
        assertEquals(BedStatus.OCCUPIED, second.getStatus()); assertEquals(student.getId(), second.studentId());
        assertEquals(second.getRoom().getCode(), student.getRoomNumber());
        var transferred = checkIns.findByRoomTransferRequestId(transfer.getId()).orElseThrow();
        assertEquals(student.getId(), transferred.studentId()); assertEquals(registration.getId(), transferred.getRegistration().getId());
        long beforeRepeat = repos.getRepository(ResidencyRecordRepository.class).count();
        transfers.getById(transfer.getId()); em.flush();
        assertEquals(beforeRepeat, repos.getRepository(ResidencyRecordRepository.class).count());
        var checkout = new RoomCheckoutRequest(); checkout.setStudent(student); checkout.setBed(second);
        checkout.setBuilding(second.getRoom().getBuilding()); checkout.setFloor(second.getRoom().getFloor());
        checkout.setReason("Test checkout"); checkout.setExpectedCheckoutDate(java.time.LocalDate.now().minusDays(1));
        checkout.setStatus(RoomCheckoutStatus.INSPECTED); em.persist(checkout); em.flush();
        var checkouts = testService(fit.se.smartdormitorymanagementsystemserver.service.RoomCheckoutRequestService.class, dependencies);
        org.springframework.test.util.ReflectionTestUtils.setField(checkouts, "roomUtilities", utilities);
        assertEquals("approved", checkouts.approve(checkout.getId(), null).status()); em.flush();
        assertEquals(processor.getId(), checkout.getProcessedByUser().getId());
        assertEquals(BedStatus.AVAILABLE, second.getStatus()); assertNull(second.getStudent());
        assertEquals(StudentStatus.INACTIVE, student.getStatus()); assertNull(student.getRoomNumber());
        assertEquals(CheckInStatus.CANCELLED, transferred.getStatus()); assertEquals(RegistrationStatus.COMPLETED, registration.getStatus());
        assertEquals(3, repos.getRepository(ResidencyRecordRepository.class).count());
        assertEquals(new BigDecimal("2400000.00"), registration.getTotalAmount());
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
