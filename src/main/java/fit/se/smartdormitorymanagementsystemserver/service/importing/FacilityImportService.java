package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.Credential;
import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.Request;
import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.Result;
import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.RowError;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.EmployeeRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AssetService;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.EmployeeService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Nhập danh sách tài sản/phòng/nhân viên từ các dòng FE đã đọc. Mỗi dòng chạy trong một transaction riêng: dòng
 * hợp lệ được lưu dù dòng khác lỗi, và mọi lỗi (kể cả lỗi không lường trước) chỉ đánh dấu đúng dòng đó.
 */
@Service
public class FacilityImportService {
    private static final Logger log = LoggerFactory.getLogger(FacilityImportService.class);

    private final BuildingRepository buildings;
    private final FloorRepository floors;
    private final RoomRepository rooms;
    private final EnumLabelResolver labels;
    private final PlatformTransactionManager transactions;
    private final AuditLogService audit;
    private final CurrentUserService currentUser;
    private final Map<ImportKind, RowImporter> importers = new EnumMap<>(ImportKind.class);

    /** Tạo dịch vụ nhập Excel và đăng ký bộ nhập cho từng loại dữ liệu. */
    public FacilityImportService(
            BuildingRepository buildings,
            FloorRepository floors,
            RoomRepository rooms,
            AssetRepository assets,
            EmployeeRepository employees,
            AssetService assetService,
            RoomService roomService,
            EmployeeService employeeService,
            EnumLabelResolver labels,
            Validator validator,
            PlatformTransactionManager transactions,
            AuditLogService audit,
            CurrentUserService currentUser) {
        this.buildings = buildings;
        this.floors = floors;
        this.rooms = rooms;
        this.labels = labels;
        this.transactions = transactions;
        this.audit = audit;
        this.currentUser = currentUser;
        register(new AssetRowImporter(validator, assets, assetService, labels));
        register(new RoomRowImporter(validator, rooms, roomService, labels));
        register(new EmployeeRowImporter(validator, employees, employeeService, labels));
    }

    /** @param kind đoạn đường dẫn của loại danh sách: assets, rooms hoặc employees. */
    public Result run(String kind, Request request) {
        RowImporter importer = importers.get(ImportKind.fromPath(kind));
        TransactionTemplate perRow = new TransactionTemplate(transactions);
        perRow.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        // Danh mục vị trí chỉ chứa id/tên bất biến nên nạp một lần và dùng lại cho mọi dòng.
        FacilityLocationIndex locations = perRow.execute(status ->
                new FacilityLocationIndex(buildings.findAll(), floors.findAll(), rooms.findAll(), labels));

        Set<String> seenKeys = new HashSet<>();
        List<RowError> errors = new ArrayList<>();
        List<Credential> credentials = new ArrayList<>();
        int created = 0;
        int updated = 0;
        for (int index = 0; index < request.rows().size(); index++) {
            // +2: dòng 1 của file là tiêu đề.
            ImportRow row = new ImportRow(request.rows().get(index), index + 2);
            try {
                row.assertFlat();
                for (String key : importer.uniqueKeys(row)) {
                    if (!seenKeys.add(key)) {
                        throw ImportRow.invalid("Mã/tên đăng nhập/email/số điện thoại bị trùng trong file",
                                "DUPLICATE_IN_FILE");
                    }
                }
                // Mật khẩu tự sinh chỉ được ghi nhận khi transaction của dòng đã commit.
                List<Credential> rowCredentials = new ArrayList<>();
                RowImporter.Context context = new RowImporter.Context(request, locations, rowCredentials);
                boolean wasUpdate = Boolean.TRUE.equals(perRow.execute(status -> importer.importRow(row, context)));
                credentials.addAll(rowCredentials);
                if (wasUpdate) updated++;
                else created++;
            } catch (ApiException e) {
                errors.add(new RowError(row.rowNumber(), codeOf(e), fieldOf(e), e.getMessage()));
            } catch (DataIntegrityViolationException e) {
                errors.add(new RowError(row.rowNumber(), "DATA_CONFLICT", "",
                        "Dữ liệu trùng hoặc đang được sử dụng; dòng này chưa được lưu"));
            } catch (IllegalArgumentException e) {
                errors.add(new RowError(row.rowNumber(), "INVALID_FORMAT", "",
                        e.getMessage() == null ? "Định dạng không hợp lệ" : e.getMessage()));
            } catch (RuntimeException e) {
                log.error("Lỗi không lường trước khi nhập dòng {} ({})", row.rowNumber(), kind, e);
                errors.add(new RowError(row.rowNumber(), "UNEXPECTED_ERROR", "",
                        "Lỗi hệ thống khi xử lý dòng này; dòng này chưa được lưu"));
            }
        }

        if (!request.dryRun()) {
            Map<String, Object> summary = Map.of("created", created, "updated", updated, "errors", errors.size());
            audit.recordSuccessAfterCommit(
                    "IMPORT", kind.toUpperCase(Locale.ROOT) + "_IMPORTED", "Nhập danh sách từ file", kind, null, kind,
                    null, summary, currentUser.getCurrentUser(), Map.of());
        }
        return new Result(request.rows().size(), created, updated, errors.size(), request.dryRun(), errors, credentials);
    }

    /** Đăng ký bộ nhập theo loại dữ liệu. */
    private void register(RowImporter importer) {
        importers.put(importer.kind(), importer);
    }

    /** Mã lỗi của dòng; không có thì INVALID_ROW. */
    private static String codeOf(ApiException error) {
        return error.getCode() == null ? "INVALID_ROW" : error.getCode();
    }

    /** Tên trường gây lỗi (nếu có). */
    private static String fieldOf(ApiException error) {
        return error.getDetails() instanceof Map<?, ?> details ? Objects.toString(details.get("field"), "") : "";
    }
}
