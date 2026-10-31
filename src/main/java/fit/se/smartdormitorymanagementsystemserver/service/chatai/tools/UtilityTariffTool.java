package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.service.UtilityTariffService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class UtilityTariffTool extends PublicDataChatAiTool {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final List<String> COMMODITIES = List.of("ELECTRICITY", "WATER");

    private final UtilityTariffService tariffs;

    public UtilityTariffTool(ChatAiDataShaper shaper, DatabaseQueryReader reader, UtilityTariffService tariffs) {
        super(shaper, reader);
        this.tariffs = tariffs;
    }

    @Override
    public String name() {
        return "bieu_gia_dien_nuoc";
    }

    @Override
    public String description() {
        return "Bậc giá điện/nước đang có hiệu lực hôm nay; chỉ trả giá từ database, không suy đoán khi chưa "
                + "cấu hình.";
    }

    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        List<Map<String, Object>> rows = new ArrayList<>();
        LocalDate today = LocalDate.now(VIETNAM);
        for (String commodity : COMMODITIES) {
            var tariff = tariffs.tariffAt(commodity, today);
            if (tariff == null) continue;
            for (var tier : tariff.getTiers()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("commodity", commodity);
                row.put("pricingMode", tariff.getPricingMode());
                row.put("effectiveFrom", tariff.getEffectiveFrom().toString());
                row.put("lowerInclusive", tier.getLowerInclusive());
                row.put("upperExclusive", tier.getUpperExclusive());
                row.put("unitPrice", tier.getUnitPrice());
                rows.add(row);
            }
        }
        Map<String, Object> data = Map.of("total", rows.size(), "items", rows);
        return ChatAiToolOutput.of(shaper.tree(data), reader.table("tariffs", rows, rows.size()));
    }
}
