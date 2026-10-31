package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class CheckInsTool extends EntityLookupTool {
    public CheckInsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader) {
        super(shaper, reader);
    }

    @Override
    public String name() {
        return "nhan_phong";
    }

    @Override
    protected String entity() {
        return "check_ins";
    }

    @Override
    protected String summary() {
        return "Lượt nhận phòng, trạng thái và ngày nhận phòng thực tế.";
    }

    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.CHECK_IN_READ);
    }

    @Override
    public String dataSourceId() {
        return ChatAiDataSources.MANAGEMENT_DATA;
    }

    @Override
    protected List<Binding> bindings() {
        return List.of(
                Binding.date("tu_ngay", "actualCheckInDate", "gte"),
                Binding.date("den_ngay", "actualCheckInDate", "lte"),
                Binding.status("trang_thai", "status", "Trạng thái nhận phòng."));
    }
}
