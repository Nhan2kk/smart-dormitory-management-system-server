package fit.se.smartdormitorymanagementsystemserver.service.chatai.query;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.models.AssetMaintenanceRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.IotDevice;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.ChatAiConfigurationRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Danh mục đóng của structured query: dữ liệu do model gửi không bao giờ trở thành tên entity, đoạn SQL hay đường
 * dẫn JPA. Mỗi thực thể khai báo quyền xem, nguồn dữ liệu, phạm vi khi sinh viên hỏi và danh sách trường được phép.
 */
@Component
public class ChatAiQueryableRegistry {
    /** Kiểu trường truy vấn được. */
    public enum FieldType { TEXT, NUMBER, MONEY, DATE, ENUM, BOOLEAN }

    /** Phạm vi bắt buộc áp khi sinh viên tra cứu; {@code null} trong {@link Entity} = sinh viên không được xem. */
    public enum StudentScope {
        /** Dữ liệu công khai (tòa, tầng, đợt đăng ký chưa hủy). */
        PUBLIC,
        /** Chính hồ sơ của sinh viên. */
        SELF,
        /** Phòng sinh viên đang ở. */
        OWN_ROOM,
        /** Bản ghi gắn với phòng sinh viên đang ở. */
        IN_OWN_ROOM,
        /** Hóa đơn điện nước mà sinh viên là thành viên phòng tại kỳ đó. */
        UTILITY_MEMBER,
        /** Bản ghi có trường sở hữu ({@link Entity#ownerPath()}) trỏ tới sinh viên. */
        OWNER
    }

    /** Một trường được phép truy vấn: kiểu, có lọc/nhóm được không, có nhạy cảm không, đường dẫn thuộc tính. */
    public record QueryableField(
            String name, FieldType type, boolean filterable, boolean groupable, boolean sensitive, String path) {}

    /** Một thực thể được phép truy vấn: quyền cần có, nguồn dữ liệu, phạm vi sinh viên, các trường. */
    public record Entity(
            String name,
            String description,
            Class<?> entityClass,
            String authority,
            String source,
            boolean adminOnly,
            StudentScope studentScope,
            String ownerPath,
            List<QueryableField> fields) {

        /** Trường theo tên; không có thì báo lỗi. */
        public QueryableField field(String name) {
            return fields.stream()
                    .filter(field -> field.name().equals(name))
                    .findFirst()
                    .orElseThrow(() -> new ChatAiToolException("Trường không được phép: " + name));
        }

        /** Sinh viên dùng nguồn "dữ liệu cá nhân" thay cho "số liệu quản lý". */
        public String sourceFor(ChatAiCaller caller) {
            boolean student = caller.role() == UserRole.STUDENT;
            return student && ChatAiDataSources.MANAGEMENT_DATA.equals(source) ? ChatAiDataSources.PERSONAL_DATA : source;
        }
    }

    /** Thực thể cơ sở vật chất sinh viên được xem trong phạm vi của mình mà không cần quyền chức năng. */
    private static final Set<Class<?>> STUDENT_FACILITY_ENTITIES =
            Set.of(Room.class, Bed.class, Building.class, Floor.class, Asset.class);

    private final List<Entity> entities;
    private final ChatAiConfigurationRepository configurations;

    /** Danh mục thực thể truy vấn được, đọc cấu hình bật/tắt nguồn dữ liệu. */
    public ChatAiQueryableRegistry(ChatAiConfigurationRepository configurations) {
        this.configurations = configurations;
        this.entities = List.copyOf(catalog());
    }

    /** Các thực thể người hỏi được truy vấn theo quyền và cấu hình. */
    public List<Entity> available(ChatAiCaller caller, ChatAiConfiguration configuration) {
        return entities.stream().filter(entity -> permitted(entity, caller, configuration)).toList();
    }

    /** Thực thể theo tên nếu người hỏi được phép; không thì báo lỗi. */
    public Entity require(String name, ChatAiCaller caller) {
        ChatAiConfiguration configuration = configurations.findById("DEFAULT").orElse(null);
        return entities.stream()
                .filter(entity -> entity.name().equals(name) && permitted(entity, caller, configuration))
                .findFirst()
                .orElseThrow(() -> new ChatAiToolException(
                        "Thực thể không tồn tại, nguồn bị tắt hoặc tài khoản chưa được cấp quyền."));
    }

    /** Người hỏi có được truy vấn thực thể không (vai trò, quyền, nguồn dữ liệu đang bật). */
    public boolean permitted(Entity entity, ChatAiCaller caller, ChatAiConfiguration configuration) {
        if (caller == null || caller.role() == null) return false;
        if (entity.adminOnly() && caller.role() != UserRole.ADMIN) return false;
        boolean needsAuthority = !entity.authority().isEmpty();
        if (caller.role() == UserRole.STUDENT) {
            if (entity.studentScope() == null) return false;
            boolean facility = STUDENT_FACILITY_ENTITIES.contains(entity.entityClass());
            if (!facility && needsAuthority && !caller.has(entity.authority())) return false;
        } else if (needsAuthority && !caller.has(entity.authority())) {
            return false;
        }
        if (configuration == null) return true;
        String parent = caller.role() == UserRole.STUDENT
                ? ChatAiDataSources.PERSONAL_DATA
                : ChatAiDataSources.MANAGEMENT_DATA;
        return ChatAiToolRegistry.enabled(parent, configuration)
                && ChatAiToolRegistry.enabled(entity.sourceFor(caller), configuration);
    }

    // ---------------------------------------------------------------- Danh mục

    /** Khai báo toàn bộ thực thể và trường cho phép truy vấn. */
    private static List<Entity> catalog() {
        String facility = ChatAiDataSources.FACILITY_DATA;
        String management = ChatAiDataSources.MANAGEMENT_DATA;
        List<Entity> catalog = new ArrayList<>();
        catalog.add(new EntityBuilder("rooms", "Phòng", Room.class, facility)
                .authority(PermissionCodes.ROOM_READ).student(StudentScope.OWN_ROOM)
                .text("id").text("code").text("building", "floor.building.name").text("floor", "floor.name")
                .text("type").number("capacity").bool("hasBunkBeds").money("price")
                .enumeration("status").build());
        catalog.add(new EntityBuilder("beds", "Giường", Bed.class, facility)
                .authority(PermissionCodes.ROOM_READ).owner("student.id")
                .text("id").text("code").text("room", "room.code").text("building", "room.floor.building.name")
                .enumeration("status").text("studentName", "student.fullName").build());
        catalog.add(new EntityBuilder("buildings", "Tòa nhà", Building.class, facility)
                .authority(PermissionCodes.ROOM_READ).student(StudentScope.PUBLIC)
                .text("id").text("name").enumeration("status").build());
        catalog.add(new EntityBuilder("floors", "Tầng", Floor.class, facility)
                .authority(PermissionCodes.ROOM_READ).student(StudentScope.PUBLIC)
                .text("id").text("name").text("building", "building.name").enumeration("status").build());
        catalog.add(new EntityBuilder("assets", "Tài sản", Asset.class, facility)
                .authority(PermissionCodes.ASSET_READ).student(StudentScope.IN_OWN_ROOM)
                .text("id").text("code").text("name").text("type").text("building", "building.name")
                .text("floor", "floor.name").text("room", "room.code").enumeration("condition")
                .enumeration("status").date("inUseDate").build());
        catalog.add(new EntityBuilder("students", "Sinh viên", Student.class, management)
                .authority(PermissionCodes.STUDENT_READ).student(StudentScope.SELF)
                .text("id").text("studentCode").text("fullName").text("faculty").text("className")
                .enumeration("status").build());
        catalog.add(new EntityBuilder("employees", "Nhân viên", Employee.class, ChatAiDataSources.STAFF_DATA)
                .adminOnly()
                .text("id").text("employeeCode").text("fullName").text("position").text("department")
                .enumeration("status").enumeration("role").date("hiredDate").build());
        catalog.add(new EntityBuilder("bills", "Hóa đơn phát sinh", Bill.class, management)
                .authority(PermissionCodes.BILL_READ).owner("student.id")
                .text("id").text("studentCode").text("title").enumeration("billType").enumeration("sourceType")
                .money("amount").enumeration("status").date("createdAt").date("paidAt").build());
        catalog.add(new EntityBuilder("room_utility_bills", "Hóa đơn điện nước phòng", RoomUtilityBill.class, management)
                .authority(PermissionCodes.BILL_READ).student(StudentScope.UTILITY_MEMBER)
                .text("id").text("roomCode").text("building", "room.floor.building.name").money("amount")
                .number("electricityKwh").number("waterM3").enumeration("status").date("periodFrom")
                .date("periodTo").date("paidAt").build());
        catalog.add(new EntityBuilder("maintenance_requests", "Yêu cầu bảo trì", SupportMaintenanceRequest.class,
                        management)
                .authority(PermissionCodes.MAINTENANCE_READ).owner("student.id")
                .text("id").text("title").text("building", "building.name").text("room", "room.code")
                .enumeration("priority").enumeration("status").date("submittedAt").build());
        catalog.add(new EntityBuilder("registrations", "Đơn đăng ký", Registration.class, management)
                .authority(PermissionCodes.REGISTRATION_READ).owner("student.id")
                .text("id").text("studentCode", "student.studentCode").text("campaign", "campaign.code")
                .text("building", "historicalBuildingName").text("room", "bed.room.code").enumeration("status")
                .money("monthlyPrice").money("totalAmount").date("createdAt").date("paidAt").build());
        catalog.add(new EntityBuilder("iot_incidents", "Sự cố IoT", IotIncident.class, management)
                .authority(PermissionCodes.UTILITY_INFO_READ).student(StudentScope.IN_OWN_ROOM)
                .text("id").text("roomCode").text("building", "room.floor.building.name").enumeration("type")
                .enumeration("severity").enumeration("status").number("riskScore").date("firstDetectedAt").build());
        catalog.add(new EntityBuilder("iot_devices", "Thiết bị IoT", IotDevice.class, facility)
                .authority(PermissionCodes.UTILITY_INFO_READ)
                .text("id").text("room", "room.code").build());
        catalog.add(new EntityBuilder("asset_maintenance", "Lịch sử bảo trì tài sản", AssetMaintenanceRecord.class,
                        facility)
                .authority(PermissionCodes.ASSET_READ)
                .text("id").text("assetCode", "asset.code").text("building", "asset.building.name")
                .text("room", "asset.room.code").date("maintenanceDate").money("cost").build());
        catalog.add(new EntityBuilder("transfer_requests", "Yêu cầu chuyển phòng", RoomTransferRequest.class, management)
                .authority(PermissionCodes.ROOM_TRANSFER_READ).owner("student.id")
                .text("id").text("studentName").text("room", "currentBed.room.code").text("desiredRoom", "desiredBed.room.code")
                .enumeration("status").date("submittedAt").build());
        catalog.add(new EntityBuilder("checkout_requests", "Yêu cầu trả phòng", RoomCheckoutRequest.class, management)
                .authority(PermissionCodes.ROOM_CHECKOUT_READ).owner("student.id")
                .text("id").text("studentName").text("room", "bed.room.code").enumeration("status")
                .date("submittedAt").build());
        catalog.add(new EntityBuilder("check_ins", "Lượt nhận phòng", CheckInRecord.class, management)
                .authority(PermissionCodes.CHECK_IN_READ).owner("registration.student.id")
                .text("id").text("studentName", "registration.student.fullName").text("room", "bed.room.code").enumeration("status")
                .date("actualCheckInDate").date("expectedCheckInDate").build());
        catalog.add(new EntityBuilder("campaigns", "Đợt đăng ký", RegistrationCampaign.class, management)
                .authority(PermissionCodes.REGISTRATION_READ).student(StudentScope.PUBLIC)
                .text("id").text("code").text("name").number("totalQuota").date("registrationStart")
                .date("registrationEnd").date("closedEarlyAt").date("cancelledAt").build());
        return catalog;
    }

    /** Khai báo thực thể theo kiểu fluent để danh mục dễ đọc và rà soát. */
    private static final class EntityBuilder {
        private final String name;
        private final String description;
        private final Class<?> entityClass;
        private final String source;
        private final List<QueryableField> fields = new ArrayList<>();
        private String authority = "";
        private boolean adminOnly;
        private StudentScope studentScope;
        private String ownerPath;

        /** Bắt đầu khai báo một thực thể. */
        EntityBuilder(String name, String description, Class<?> entityClass, String source) {
            this.name = name;
            this.description = description;
            this.entityClass = entityClass;
            this.source = source;
        }

        /** Quyền cần có để truy vấn thực thể. */
        EntityBuilder authority(String value) {
            authority = value;
            return this;
        }

        /** Chỉ ADMIN được truy vấn. */
        EntityBuilder adminOnly() {
            adminOnly = true;
            return this;
        }

        /** Phạm vi bắt buộc khi sinh viên truy vấn. */
        EntityBuilder student(StudentScope scope) {
            studentScope = scope;
            return this;
        }

        /** Sinh viên chỉ xem bản ghi của chính mình theo đường dẫn chủ sở hữu. */
        EntityBuilder owner(String path) {
            studentScope = StudentScope.OWNER;
            ownerPath = path;
            return this;
        }

        /** Trường văn bản cùng tên thuộc tính. */
        EntityBuilder text(String fieldName) {
            return text(fieldName, fieldName);
        }

        /** Trường văn bản ánh xạ tới đường dẫn thuộc tính. */
        EntityBuilder text(String fieldName, String path) {
            return field(fieldName, FieldType.TEXT, path);
        }

        /** Trường số. */
        EntityBuilder number(String fieldName) {
            return field(fieldName, FieldType.NUMBER, fieldName);
        }

        /** Trường tiền. */
        EntityBuilder money(String fieldName) {
            return field(fieldName, FieldType.MONEY, fieldName);
        }

        /** Trường ngày/thời gian. */
        EntityBuilder date(String fieldName) {
            return field(fieldName, FieldType.DATE, fieldName);
        }

        /** Trường enum. */
        EntityBuilder enumeration(String fieldName) {
            return field(fieldName, FieldType.ENUM, fieldName);
        }

        /** Trường đúng/sai. */
        EntityBuilder bool(String fieldName) {
            return field(fieldName, FieldType.BOOLEAN, fieldName);
        }

        /** Mọi trường lọc được; trường ngày không dùng để nhóm. */
        private EntityBuilder field(String fieldName, FieldType type, String path) {
            fields.add(new QueryableField(fieldName, type, true, type != FieldType.DATE, false, path));
            return this;
        }

        /** Hoàn tất khai báo thực thể. */
        Entity build() {
            return new Entity(
                    name, description, entityClass, authority, source, adminOnly, studentScope, ownerPath,
                    List.copyOf(fields));
        }
    }
}
