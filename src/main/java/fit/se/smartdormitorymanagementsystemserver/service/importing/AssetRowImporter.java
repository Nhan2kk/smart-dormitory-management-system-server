package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AssetService;
import jakarta.validation.Validator;
import java.util.Optional;

/** Tài sản: vị trí tòa/tầng/phòng tùy chọn; ô tình trạng/trạng thái trống giữ giá trị hiện có khi UPSERT. */
class AssetRowImporter extends RowImporter {
    private final AssetRepository assets;
    private final AssetService assetService;
    private final EnumLabelResolver labels;

    /** Bộ nhập dòng tài sản. */
    AssetRowImporter(Validator validator, AssetRepository assets, AssetService assetService, EnumLabelResolver labels) {
        super(validator);
        this.assets = assets;
        this.assetService = assetService;
        this.labels = labels;
    }

    /** Loại dữ liệu: tài sản. */
    @Override
    ImportKind kind() {
        return ImportKind.ASSETS;
    }

    /** Nhập một dòng tài sản: tạo mới hoặc cập nhật theo mã; trả true nếu là tạo mới. */
    @Override
    boolean importRow(ImportRow row, Context context) {
        String code = row.required("code");
        Optional<Asset> existing = assets.findByCodeIgnoreCase(code);
        context.assertMode(existing.isPresent());
        FacilityLocationIndex.Location location =
                context.locations().resolve(row.text("building"), row.text("floor"), row.text("room"), false);

        String condition = labels.resolve(
                row.text("condition"),
                existing.map(asset -> asset.getCondition().name()).orElse("GOOD"),
                "GOOD", "DAMAGED", "MAINTENANCE");
        String status = labels.resolve(
                row.text("status"),
                existing.map(asset -> asset.getStatus().name()).orElse("ACTIVE"),
                "ACTIVE", "INACTIVE");
        AssetRequest request = new AssetRequest(
                code,
                row.required("name"),
                row.required("type"),
                location.buildingId(),
                location.floorId(),
                location.roomId(),
                condition,
                status,
                row.date("inUseDate"),
                row.text("notes"));
        validate(request);
        ImportRow.maxLength(code, 30, "Mã tài sản");
        ImportRow.maxLength(request.name(), 150, "Tên tài sản");
        ImportRow.maxLength(request.type(), 50, "Loại tài sản");

        if (!context.dryRun()) {
            if (existing.isPresent()) {
                assetService.updateAsset(existing.get().getId(), request);
            } else {
                assetService.createAsset(request);
            }
        }
        return existing.isPresent();
    }
}
