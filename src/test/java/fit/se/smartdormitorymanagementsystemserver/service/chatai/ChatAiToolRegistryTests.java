package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import static org.assertj.core.api.Assertions.assertThat;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiDataSourceSetting;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCatalog;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChatAiToolRegistryTests {
    private static final Set<String> STUDENT_AUTHORITIES = Set.of(
            "sinh_vien.xem", "ho_so_cu_tru.xem", "hoa_don.xem", "chuyen_phong.xem", "tra_phong.xem",
            "bao_tri.xem", "dang_ky.xem", "co_so_vat_chat.xem", "bang_dieu_khien.xem", "iot.xem");

    private final ChatAiToolCatalogFixture fixture = new ChatAiToolCatalogFixture();
    private final ChatAiToolRegistry registry = fixture.registry;

    @Test
    void studentOnlyGetsPersonalToolsEvenWithManagementAuthorities() {
        var caller = new ChatAiCaller("s1", UserRole.STUDENT, STUDENT_AUTHORITIES);

        List<ChatAiTool> tools = registry.availableFor(caller, configuration(true, true));

        assertThat(tools).isNotEmpty().allMatch(tool -> tool.scope() == ChatAiToolScope.PERSONAL);
        assertThat(names(tools)).doesNotContain(
                "tong_quan_ky_tuc_xa", "cong_no_tong_hop", "tra_cuu_sinh_vien", "thong_ke_sinh_vien");
    }

    @Test
    void adminGetsEveryManagementToolAndNoPersonalTool() {
        var caller = new ChatAiCaller("a1", UserRole.ADMIN, Set.of());

        List<ChatAiTool> tools = registry.availableFor(caller, configuration(true, true));

        assertThat(names(tools)).containsExactlyInAnyOrder(
                "tong_quan_ky_tuc_xa", "cong_no_tong_hop", "tim_phong_trong", "su_co_iot_dang_mo",
                "yeu_cau_dang_cho", "dang_ky_dang_cho", "thong_ke_sinh_vien", "tra_cuu_sinh_vien");
    }

    @Test
    void employeeIsLimitedToGrantedPermissions() {
        var caller = new ChatAiCaller("e1", UserRole.EMPLOYEE, Set.of("bang_dieu_khien.xem", "bao_tri.xem"));

        List<String> names = names(registry.availableFor(caller, configuration(true, true)));

        assertThat(names).containsExactlyInAnyOrder("tong_quan_ky_tuc_xa", "yeu_cau_dang_cho");
        assertThat(names).doesNotContain("cong_no_tong_hop", "tra_cuu_sinh_vien");
    }

    @Test
    void disabledDataSourceRemovesItsTools() {
        var student = new ChatAiCaller("s1", UserRole.STUDENT, STUDENT_AUTHORITIES);
        var admin = new ChatAiCaller("a1", UserRole.ADMIN, Set.of());

        assertThat(registry.availableFor(student, configuration(false, true))).isEmpty();
        assertThat(registry.availableFor(admin, configuration(true, false))).isEmpty();
    }

    @Test
    void personalToolsNeverAcceptAnIdentifierParameter() {
        fixture.tools.stream()
                .filter(tool -> tool.scope() == ChatAiToolScope.PERSONAL)
                .flatMap(tool -> tool.parameters().stream())
                .map(parameter -> parameter.name().toLowerCase(Locale.ROOT))
                .forEach(name -> assertThat(name).doesNotContain("id", "ma_", "mssv", "user", "sinh_vien"));
    }

    @Test
    void declarationForbidsExtraArguments() {
        ChatAiTool tool = registry.find("xem_hoa_don").orElseThrow();

        Map<String, Object> declaration = registry.declaration(tool);

        @SuppressWarnings("unchecked")
        Map<String, Object> parameters = (Map<String, Object>) declaration.get("parameters");
        assertThat(parameters).containsEntry("additionalProperties", false);
        assertThat(((Map<?, ?>) parameters.get("properties")).keySet()).isEqualTo(Set.of("nhom"));
    }

    @Test
    void toolPermissionsAreRealPermissionCodes() {
        Set<String> known = PermissionCatalog.ALL_CODES;
        fixture.tools.forEach(tool -> assertThat(known).containsAll(tool.requiredAuthorities()));
    }

    private static List<String> names(List<ChatAiTool> tools) {
        return tools.stream().map(ChatAiTool::name).toList();
    }

    private static ChatAiConfiguration configuration(boolean personal, boolean management) {
        var configuration = new ChatAiConfiguration();
        configuration.setDataSources(List.of(
                source(ChatAiDataSources.PERSONAL_DATA, personal),
                source(ChatAiDataSources.MANAGEMENT_DATA, management)));
        return configuration;
    }

    private static ChatAiDataSourceSetting source(String id, boolean enabled) {
        var source = new ChatAiDataSourceSetting();
        source.setId(id);
        source.setEnabled(enabled);
        return source;
    }
}
