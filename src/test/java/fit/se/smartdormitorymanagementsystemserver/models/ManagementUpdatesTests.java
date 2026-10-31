package fit.se.smartdormitorymanagementsystemserver.models;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos;
import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.*;
import fit.se.smartdormitorymanagementsystemserver.service.room.RoomDeletionPolicy;
import fit.se.smartdormitorymanagementsystemserver.service.importing.*;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.*;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.*;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.query.StructuredQuerySpec.Filter;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.orm.jpa.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Real H2/JPA transactions and repositories, no Spring application, external DB or AI key. */
class ManagementUpdatesTests {
    static SessionFactory factory;
    static JpaTransactionManager manager;
    EntityManager em;
    JpaRepositoryFactory repos;
    CurrentUserService current;
    AuditLogService audit;
    BusinessNotifier notifier;
    RoomService rooms;
    RoomTypeService pricing;
    EmployeeService employees;
    StructuredQueryExecutor query;
    StructuredQueryValidator queryValidator;
    ChatAiQueryableRegistry catalog;
    BCryptPasswordEncoder encoder=new BCryptPasswordEncoder(4);
    @BeforeAll static void schema()throws Exception {
        factory=EntityRelationshipSchemaTests.configuration("management_updates").buildSessionFactory();manager=new JpaTransactionManager(factory);
        try(var session=factory.openSession()){var tx=session.beginTransaction();session.createNativeMutationQuery("create sequence if not exists employee_code_seq start with 1 increment by 1").executeUpdate();tx.commit();}
    }
    @AfterAll static void close(){if(factory!=null)factory.close();}
    @BeforeEach void services(){
        em=SharedEntityManagerCreator.createSharedEntityManager(factory);repos=new JpaRepositoryFactory(em);
        current=mock(CurrentUserService.class);audit=mock(AuditLogService.class);notifier=mock(BusinessNotifier.class);
        rooms=new RoomService(new EntityReferenceResolver(em),repo(RoomRepository.class),repo(BuildingRepository.class),repo(FloorRepository.class),repo(BedRepository.class),repo(StudentRepository.class),repo(IotDeviceRepository.class),repo(IotIncidentRepository.class));
        ReflectionTestUtils.setField(rooms,"roomUtilities",mock(RoomUtilityService.class));ReflectionTestUtils.setField(rooms,"deletionPolicy",new RoomDeletionPolicy(em));ReflectionTestUtils.setField(rooms,"audit",audit);ReflectionTestUtils.setField(rooms,"roomTypes",repo(RoomTypeRepository.class));
        pricing=new RoomTypeService(repo(RoomTypeRepository.class),repo(RoomPriceChangeRepository.class),repo(RoomRepository.class),em,current,audit,notifier);
        employees=new EmployeeService(repo(EmployeeRepository.class),repo(UserRepository.class),repo(BuildingRepository.class),repo(RefreshTokenRepository.class),encoder,current,mock(PermissionService.class),mock(AccessControlService.class),audit,em);
        catalog=new ChatAiQueryableRegistry(repo(ChatAiConfigurationRepository.class));queryValidator=new StructuredQueryValidator(catalog,JsonMapper.builder().build());query=new StructuredQueryExecutor(em,queryValidator);
    }
    private <T>T repo(Class<T> type){return repos.getRepository(type);}
    private void rollback(Consumer<EntityManager> action){new TransactionTemplate(manager).executeWithoutResult(status->{try{action.accept(em);}finally{status.setRollbackOnly();}});}
    private Employee actor(){var actor=new Employee();actor.setUsername("admin-"+UUID.randomUUID());actor.setFullName("Quản trị kiểm thử");actor.setEmployeeCode("AD-"+UUID.randomUUID().toString().substring(0,10));actor.setPosition("Quản trị");actor.setRole(UserRole.ADMIN);actor.setPasswordHash(encoder.encode("password123"));em.persist(actor);em.flush();when(current.getCurrentUser()).thenReturn(actor);when(current.getCurrentUserId()).thenReturn(actor.getId());return actor;}
    private RoomType type(int capacity,BigDecimal price){var t=new RoomType();t.setCode("T-"+UUID.randomUUID().toString().substring(0,12));t.setName("Loại "+capacity+" người");t.setCapacity(capacity);t.setMonthlyPrice(price);em.persist(t);em.flush();return t;}
    private Room room(RoomType type){var b=new Building();b.setName("A-"+UUID.randomUUID());em.persist(b);var f=new Floor();f.setName("Tầng 1");f.setSymbol("T1");f.setBuilding(b);em.persist(f);em.flush();var response=rooms.createRoom(new RoomRequest("R-"+UUID.randomUUID().toString().substring(0,12),b.getId(),f.getId(),null,BigDecimal.TEN,type.getCapacity(),type.isHasBunkBeds(),"EMPTY",new BigDecimal("999999"),null,type.getId()));return em.find(Room.class,response.id());}
    private Asset asset(Room room,String code,String name){var a=new Asset();a.setCode(code);a.setName(name);a.setType("Điện");a.setRoom(room);a.setBuilding(room.getBuilding());a.setFloor(room.getFloor());em.persist(a);em.flush();return a;}
    private ChatAiCaller admin(){return new ChatAiCaller("admin",UserRole.ADMIN,Set.of());}

    @Test void freshRoomCanBeDeletedWithBedsAndHistoricalAssetsBlockDeletion(){rollback(s->{
        var room=room(type(4,new BigDecimal("500000")));assertEquals(4,room.getBeds().size());assertTrue(rooms.deletability(room.getId()).deletable());
        var a=asset(room,"TS-"+UUID.randomUUID().toString().substring(0,8),"Quạt");
        var usage=rooms.deletability(room.getId());assertFalse(usage.deletable());assertTrue(usage.usages().stream().anyMatch(u->u.code().equals("ASSETS")&&u.count()==1));
        assertEquals("ROOM_IN_USE",assertThrows(ApiException.class,()->rooms.deleteRoom(room.getId())).getCode());
        em.remove(a);em.flush();rooms.deleteRoom(room.getId());assertNull(em.find(Room.class,room.getId()));assertEquals(0L,repo(BedRepository.class).countByRoom_Id(room.getId()));
    });}
    @Test void everyMappedBusinessRoomOrBedReferenceBlocksDeletion()throws Exception {
        for(var entity:factory.getMetamodel().getEntities()){
            Class<?> cls=entity.getJavaType();if(Set.of(Room.class,Bed.class,IotDevice.class,RoomUtilityAccount.class).contains(cls))continue;
            var references=entity.getSingularAttributes().stream().filter(a->a.getJavaType()==Room.class||a.getJavaType()==Bed.class).toList();if(references.isEmpty())continue;
            rollback(s->{try{
                var room=room(type(1,BigDecimal.TEN));var source=new EntityRelationshipMappingTests.Fixtures(s.unwrap(org.hibernate.Session.class)).build(cls);
                var attr=references.getFirst();cls.getMethod("set"+Character.toUpperCase(attr.getName().charAt(0))+attr.getName().substring(1),attr.getJavaType()).invoke(source,attr.getJavaType()==Room.class?room:room.getBeds().getFirst());
                s.persist(source);s.flush();assertFalse(rooms.deletability(room.getId()).deletable(),cls.getSimpleName());
            }catch(Exception error){throw new AssertionError(cls.getSimpleName(),error);}});
        }
    }
    @Test void batchDeletesOnlyUnusedRooms(){rollback(s->{
        var t=type(2,BigDecimal.TEN);var fresh=room(t);var used=room(t);asset(used,"TSA-"+UUID.randomUUID().toString().substring(0,8),"Đèn");
        var result=rooms.deleteBatch(List.of(fresh.getId(),used.getId(),"missing-room"));assertEquals(List.of(fresh.getId()),result.deleted());assertTrue(result.blocked().stream().anyMatch(b->b.roomId().equals(used.getId())&&"ROOM_IN_USE".equals(b.code())));assertTrue(result.blocked().stream().anyMatch(b->"ROOM_NOT_FOUND".equals(b.code())));assertNotNull(em.find(Room.class,used.getId()));
    });}
    @Test void resizingPreservesBedHistoryAndNeverReusesAnExistingCode(){rollback(s->{
        try {
            var r=room(type(2,BigDecimal.TEN));var bed=repo(BedRepository.class).findByRoom_IdOrderByCodeAsc(r.getId()).getLast();
            var registration=(Registration)new EntityRelationshipMappingTests.Fixtures(s.unwrap(org.hibernate.Session.class)).build(Registration.class);registration.setRoom(r);registration.setBed(bed);em.persist(registration);em.flush();
            var smaller=type(1,BigDecimal.TEN);rooms.updateRoom(r.getId(),new RoomRequest(r.getCode(),r.getBuilding().getId(),r.getFloor().getId(),null,null,1,false,"EMPTY",null,null,smaller.getId()));em.flush();
            assertEquals(bed.getId(),repo(BedRepository.class).findByRoom_IdOrderByCodeAsc(r.getId()).getFirst().getId());
            var larger=type(3,BigDecimal.TEN);rooms.updateRoom(r.getId(),new RoomRequest(r.getCode(),r.getBuilding().getId(),r.getFloor().getId(),null,null,3,false,"EMPTY",null,null,larger.getId()));em.flush();
            var codes=repo(BedRepository.class).findByRoom_IdOrderByCodeAsc(r.getId()).stream().map(Bed::getCode).toList();assertEquals(List.of("01","02","03"),codes);
        }catch(Exception error){throw new AssertionError(error);}
    });}
    @Test void roomPriceComesFromTypeAndChangingPricePreservesRegistrationSnapshot(){rollback(s->{
        actor();var type=type(4,new BigDecimal("500000"));var first=room(type);var second=room(type);var other=room(type(2,new BigDecimal("700000")));
        assertEquals(0,new BigDecimal("500000").compareTo(first.getPrice()));
        try{var registration=(Registration)new EntityRelationshipMappingTests.Fixtures(s.unwrap(org.hibernate.Session.class)).build(Registration.class);registration.setRoom(first);registration.setMonthlyPrice(first.getPrice());em.persist(registration);em.flush();
            var change=pricing.changePrice(new RoomTypeDtos.PriceRequest(type.getId(),new BigDecimal("600000"),LocalDate.now(RoomTypeService.VN),"Kiểm thử"));assertEquals("APPLIED",change.status());assertEquals(2,change.affectedRooms());
            em.clear();assertEquals(0,new BigDecimal("600000").compareTo(em.find(Room.class,second.getId()).getPrice()));assertEquals(0,new BigDecimal("700000").compareTo(em.find(Room.class,other.getId()).getPrice()));assertEquals(0,new BigDecimal("500000").compareTo(em.find(Registration.class,registration.getId()).getMonthlyPrice()));
        }catch(Exception e){throw new AssertionError(e);}
    });}
    @Test void scheduledPriceCanBeCancelledAndCannotApplyEarly(){rollback(s->{
        actor();var t=type(2,BigDecimal.TEN);room(t);var c=pricing.changePrice(new RoomTypeDtos.PriceRequest(t.getId(),new BigDecimal("20"),LocalDate.now(RoomTypeService.VN).plusDays(1),"Tương lai"));
        pricing.applyScheduled(c.id());assertEquals("SCHEDULED",em.find(RoomPriceChange.class,c.id()).getStatus().name());assertEquals("CANCELLED",pricing.cancel(c.id()).status());
        pricing.applyScheduled(c.id());assertEquals(0,BigDecimal.TEN.compareTo(t.getMonthlyPrice()));
    });}
    @Test void duePriceIsAppliedOnce(){rollback(s->{
        actor();var t=type(2,BigDecimal.TEN);room(t);var c=pricing.changePrice(new RoomTypeDtos.PriceRequest(t.getId(),new BigDecimal("20"),LocalDate.now(RoomTypeService.VN).plusDays(1),"Đến hạn"));em.find(RoomPriceChange.class,c.id()).setEffectiveFrom(LocalDate.now(RoomTypeService.VN));em.flush();
        pricing.applyScheduled(c.id());pricing.applyScheduled(c.id());assertEquals("APPLIED",em.find(RoomPriceChange.class,c.id()).getStatus().name());verify(notifier,times(1)).staff(anyString(),anyString(),eq("APPLIED"),anyString(),anyString(),any(),any(),anyString());
    });}
    @Test void concurrentSchedulersApplyTheSameChangeOnlyOnce()throws Exception {
        String id=new TransactionTemplate(manager).execute(status->{actor();var t=type(2,BigDecimal.TEN);room(t);
            var c=pricing.changePrice(new RoomTypeDtos.PriceRequest(t.getId(),new BigDecimal("20"),LocalDate.now(RoomTypeService.VN).plusDays(1),"Đồng thời"));
            em.find(RoomPriceChange.class,c.id()).setEffectiveFrom(LocalDate.now(RoomTypeService.VN));return c.id();});
        var start=new java.util.concurrent.CountDownLatch(1);
        try(var executor=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var tasks=new ArrayList<java.util.concurrent.Future<?>>();
            for(int i=0;i<2;i++)tasks.add(executor.submit(()->{try{start.await();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}new TransactionTemplate(manager).executeWithoutResult(s->pricing.applyScheduled(id));}));
            start.countDown();for(var task:tasks)task.get(15,java.util.concurrent.TimeUnit.SECONDS);
        }
        verify(notifier,times(1)).staff(anyString(),eq(id),eq("APPLIED"),anyString(),anyString(),any(),any(),anyString());
        new TransactionTemplate(manager).executeWithoutResult(s->assertEquals("APPLIED",em.find(RoomPriceChange.class,id).getStatus().name()));
    }
    @Test void structuredTotalsAndGroupingUseAllRecordsAndTypedFilters(){rollback(s->{
        var r=room(type(2,BigDecimal.TEN));String marker="Quạt "+UUID.randomUUID();for(int i=0;i<27;i++)asset(r,"TS-"+UUID.randomUUID().toString().substring(0,12),marker);
        var filters=List.of(new Filter("name","eq",marker));var listing=query.execute(new StructuredQuerySpec("assets",filters,"list",null,null,null,"asc",5),admin());assertEquals(27,listing.total());assertEquals(5,listing.rows().size());assertTrue(listing.truncated());
        var grouped=query.execute(new StructuredQuerySpec("assets",filters,"count",null,"condition",null,"asc",20),admin());assertEquals(27,grouped.total());assertEquals(27L,grouped.value());assertEquals(27L,grouped.groups().getFirst().get("value"));
        var sum=query.execute(new StructuredQuerySpec("rooms",List.of(new Filter("code","eq",r.getCode())),"sum","price",null,null,"asc",20),admin());assertEquals(0,BigDecimal.TEN.compareTo((BigDecimal)sum.value()));
    });}
    @Test void structuredQueryRejectsUnknownFieldsSensitiveFieldsBadTypesAndUnauthorizedEmployees(){rollback(s->{
        for(String field:List.of("passwordHash","phone","email","cccd","room.student.passwordHash"))assertThrows(ChatAiToolException.class,()->queryValidator.validate(StructuredQuerySpec.list("students",List.of(new Filter(field,"eq","x"))),admin()));
        assertThrows(ChatAiToolException.class,()->queryValidator.validate(StructuredQuerySpec.list("employees",List.of()),new ChatAiCaller("staff",UserRole.EMPLOYEE,Set.of("co_so_vat_chat.xem"))));
        assertThrows(ChatAiToolException.class,()->queryValidator.validate(new StructuredQuerySpec("assets",List.of(),"count",null,null,null,"asc",51),admin()));
        assertThrows(ChatAiToolException.class,()->queryValidator.validate(StructuredQuerySpec.list("rooms",List.of(new Filter("capacity","eq","DROP TABLE"))),admin()));
        assertThrows(ChatAiToolException.class,()->queryValidator.parse(Map.of("entity","assets","sql","select * from users")));
    });}
    @Test void studentQueriesAreScopedToOwnProfileAndCurrentRoom(){rollback(s->{
        var r1=room(type(1,BigDecimal.TEN));var r2=room(type(1,BigDecimal.ONE));
        try{var fixture=new EntityRelationshipMappingTests.Fixtures(s.unwrap(org.hibernate.Session.class));var first=(Student)fixture.persist(Student.class);fixture.persist(Student.class);
            var bed=r1.getBeds().getFirst();bed.setStudent(first);bed.setStatus(BedStatus.OCCUPIED);asset(r1,"SELF-"+UUID.randomUUID().toString().substring(0,8),"Quạt");asset(r2,"OTHER-"+UUID.randomUUID().toString().substring(0,8),"Quạt");em.flush();
            var caller=new ChatAiCaller(first.getId(),UserRole.STUDENT,Set.of("sinh_vien.xem"));assertEquals(1,query.execute(StructuredQuerySpec.list("students",List.of()),caller).total());assertEquals(1,query.execute(StructuredQuerySpec.list("assets",List.of()),caller).total());assertEquals(0,query.execute(StructuredQuerySpec.list("rooms",List.of(new Filter("code","eq",r2.getCode()))),caller).total());
            assertThrows(ChatAiToolException.class,()->query.execute(StructuredQuerySpec.list("bills",List.of()),caller));
        }catch(Exception e){throw new AssertionError(e);}
    });}
    @Test void newSourceTogglesCannotBeBypassedByStructuredQueries(){rollback(s->{
        var config=new ChatAiConfiguration();config.setId("DEFAULT");var source=new ChatAiDataSourceSetting();source.setId(ChatAiDataSources.STAFF_DATA);source.setEnabled(false);config.getDataSources().add(source);
        // Read registry's policy without persisting a partial runtime configuration.
        var entity=catalog.available(admin(),null).stream().filter(e->e.name().equals("employees")).findFirst().orElseThrow();assertFalse(catalog.permitted(entity,admin(),config));
    });}
    private EmployeeDtos.Request employee(String username,String email){return new EmployeeDtos.Request(username,"Nhân viên kiểm thử",email,null,null,null,null,"Nhân viên","Quản lý",LocalDate.now(),"EMPLOYEE",null,Set.of());}
    @Test void employeeCreationStatusDeletionAndDuplicateIdentityAreEnforced(){rollback(s->{
        actor();String username="nv-"+UUID.randomUUID(),email=username+"@example.test";var created=employees.create(employee(username,email));assertNotNull(created.temporaryPassword());assertTrue(created.employee().employeeCode().startsWith("NV"));
        assertTrue(encoder.matches(created.temporaryPassword(),em.find(Employee.class,created.employee().id()).getPasswordHash()));assertEquals("USERNAME_EXISTS",assertThrows(ApiException.class,()->employees.create(employee(username,email))).getCode());
        assertEquals("EMAIL_EXISTS",assertThrows(ApiException.class,()->employees.create(employee("different-"+UUID.randomUUID(),email))).getCode());
        employees.status(new EmployeeDtos.Status(created.employee().id(),"INACTIVE","Nghỉ việc"));assertFalse(em.find(Employee.class,created.employee().id()).isActive());
        employees.delete(created.employee().id());assertThrows(ApiException.class,()->employees.detail(created.employee().id()));assertEquals(0,employees.search(new EmployeeDtos.Search(0,20,username,null,null,null,null)).totalElements());
    });}
    @Test void employeeCannotDeleteSelfOrDisableLastAdmin(){rollback(s->{em.createQuery("update User u set u.active=false where u.role=fit.se.smartdormitorymanagementsystemserver.enums.UserRole.ADMIN").executeUpdate();var actor=actor();assertEquals("CANNOT_DELETE_SELF",assertThrows(ApiException.class,()->employees.delete(actor.getId())).getCode());assertEquals("LAST_ADMIN",assertThrows(ApiException.class,()->employees.status(new EmployeeDtos.Status(actor.getId(),"INACTIVE","Kiểm thử"))).getCode());});}

    @Test void importDryRunDoesNotWriteAndRealImportCommitsOnlyValidRows(){
        String prefix=UUID.randomUUID().toString().substring(0,8);String[] building=new String[1];
        new TransactionTemplate(manager).executeWithoutResult(status->{actor();var room=room(type(2,BigDecimal.TEN));building[0]=room.getBuilding().getName();});
        var validator=jakarta.validation.Validation.buildDefaultValidatorFactory();
        var importer=new FacilityImportService(repo(BuildingRepository.class),repo(FloorRepository.class),repo(RoomRepository.class),repo(AssetRepository.class),repo(RoomTypeRepository.class),repo(UserRepository.class),new AssetService(repo(AssetRepository.class),repo(AssetMaintenanceRecordRepository.class),repo(BuildingRepository.class),repo(FloorRepository.class),repo(RoomRepository.class)),rooms,employees,new EnumLabelResolver(),validator.getValidator(),manager,audit,current);
        List<Map<String,Object>> rows=List.of(Map.of("code","OK-"+prefix,"name","Quạt","type","Điện","condition","Tốt","building",building[0]),Map.of("code","BAD-"+prefix,"name","Đèn","type","Điện","building","Không có tòa"),Map.of("code","OK-"+prefix,"name","Trùng","type","Điện"));
        var dry=importer.run("assets",new ImportDtos.Request("CREATE_ONLY",true,rows));assertEquals(1,dry.created());assertEquals(2,dry.errors().size());
        new TransactionTemplate(manager).executeWithoutResult(status->assertFalse(repo(AssetRepository.class).existsByCodeIgnoreCase("OK-"+prefix)));
        var result=importer.run("assets",new ImportDtos.Request("CREATE_ONLY",false,rows));assertEquals(1,result.created());assertEquals(2,result.skipped());
        var upsert=importer.run("assets",new ImportDtos.Request("UPSERT",false,List.of(Map.of("code","OK-"+prefix,"name","Đã sửa","type","Điện"))));assertEquals(1,upsert.updated());
        new TransactionTemplate(manager).executeWithoutResult(status->assertEquals("Đã sửa",repo(AssetRepository.class).findByCodeIgnoreCase("OK-"+prefix).orElseThrow().getName()));validator.close();
    }
    @Test void privacyBoundaryScrubsNestedEvidenceAndUiRows(){
        var shaper=new ChatAiDataShaper(JsonMapper.builder().build());var data=shaper.tree(Map.of("phone","0901234567","passwordHash","secret","nested",Map.of("email","sv@example.test","accountNumber","12345"),"total",27));
        var safe=shaper.secure(ChatAiToolOutput.of(data));assertFalse(safe.data().has("passwordHash"));assertFalse(safe.data().path("nested").has("accountNumber"));assertEquals("***567",safe.data().path("phone").asText());assertEquals(27,safe.data().path("total").asInt());
        var stats=shaper.secure(ChatAiToolOutput.of(shaper.tree(Map.of("stats",List.of(Map.of("key","phone","value","0901234567"),Map.of("key","bankAccount","value","secret"))))));
        assertEquals("***567",stats.data().path("stats").get(0).path("value").asText());assertTrue(stats.data().path("stats").get(1).path("value").isNull());
    }
}
