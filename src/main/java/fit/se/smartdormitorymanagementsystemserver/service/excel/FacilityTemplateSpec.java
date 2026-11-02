package fit.se.smartdormitorymanagementsystemserver.service.excel;

import fit.se.smartdormitorymanagementsystemserver.service.importing.ImportKind;
import java.util.List;

/**
 * Nội dung file mẫu của từng loại danh sách: tiêu đề, ghi chú đầu trang, các cột và lưu ý ở sheet
 * hướng dẫn. Quy định từng cột khớp với các {@code RowImporter} và {@code EnumLabelResolver}.
 *
 * @param catalog các loại danh mục (tòa/tầng/phòng) cần tra khi điền file
 */
public record FacilityTemplateSpec(
        String sheetName,
        String title,
        String note,
        List<FacilityImportColumn> columns,
        List<String> remarks,
        List<CatalogScope> catalog) {

    /** Loại mục trong sheet "Danh mục". */
    public enum CatalogScope {
        BUILDING,
        FLOOR,
        ROOM
    }

    private static final String DATE_RULE = "Ngày/tháng/năm (dd/mm/yyyy) hoặc yyyy-mm-dd";
    private static final List<String> COMMON_REMARKS = List.of(
            "Tối đa 1000 dòng mỗi lần nhập. Dòng trống được bỏ qua.",
            "Chế độ \"Chỉ tạo mới\": mã đã tồn tại sẽ báo lỗi. Chế độ \"Tạo mới hoặc cập nhật theo mã\": cập nhật hồ sơ đã có.",
            "Khi cập nhật, ô trống sẽ xóa dữ liệu tùy chọn; riêng trạng thái, tình trạng và vai trò trống được giữ nguyên.",
            "Luôn bấm \"Kiểm tra dữ liệu\" trước khi nhập để xem trước các dòng lỗi.");

    /** Mẫu nhập theo loại dữ liệu (tài sản, phòng, nhân viên). */
    public static FacilityTemplateSpec of(ImportKind kind) {
        return switch (kind) {
            case ASSETS -> assets();
            case ROOMS -> rooms();
            case EMPLOYEES -> employees();
        };
    }

    /** Mẫu nhập tài sản. */
    private static FacilityTemplateSpec assets() {
        return new FacilityTemplateSpec(
                "Danh sách tài sản",
                "MẪU NHẬP DANH SÁCH TÀI SẢN",
                "Cột có dấu * là bắt buộc. Nhập mỗi tài sản một dòng, bắt đầu từ dòng 5; không đổi tên hay thứ tự cột. "
                        + "Tòa/tầng/phòng ghi theo tên hoặc mã trong sheet \"Danh mục\".",
                List.of(
                        FacilityImportColumn.text("Mã tài sản *", 16, true,
                                "Tối đa 30 ký tự; không trùng tài sản đã có", "TS-B2-0001"),
                        FacilityImportColumn.text("Tên tài sản *", 26, true, "Tối đa 150 ký tự", "Quạt trần"),
                        FacilityImportColumn.text("Loại *", 16, true, "Tối đa 50 ký tự", "Điện"),
                        FacilityImportColumn.text("Tòa", 12, false, "Tên hoặc mã tòa trong Danh mục", "B2"),
                        FacilityImportColumn.text("Tầng", 12, false,
                                "Tên hoặc ký hiệu tầng, phải thuộc tòa đã ghi", "Tầng 3"),
                        FacilityImportColumn.text("Phòng", 12, false,
                                "Mã phòng; có thể bỏ trống tòa/tầng khi đã ghi phòng", "B2-305"),
                        FacilityImportColumn.choice("Tình trạng", 15, false,
                                "Tốt, Hư hỏng hoặc Đang bảo trì; trống là Tốt", "Tốt",
                                "Tốt", "Hư hỏng", "Đang bảo trì"),
                        FacilityImportColumn.choice("Trạng thái", 14, false,
                                "Đang dùng hoặc Ngừng dùng; trống là Đang dùng", "Đang dùng",
                                "Đang dùng", "Ngừng dùng"),
                        FacilityImportColumn.text("Ngày đưa vào sử dụng (dd/mm/yyyy)", 18, false, DATE_RULE,
                                "01/09/2026"),
                        FacilityImportColumn.text("Ghi chú", 28, false, "Tùy chọn", "")),
                COMMON_REMARKS,
                List.of(CatalogScope.BUILDING, CatalogScope.FLOOR, CatalogScope.ROOM));
    }

    /** Mẫu nhập phòng. */
    private static FacilityTemplateSpec rooms() {
        return new FacilityTemplateSpec(
                "Danh sách phòng",
                "MẪU NHẬP DANH SÁCH PHÒNG",
                "Cột có dấu * là bắt buộc. Nhập mỗi phòng một dòng, bắt đầu từ dòng 5; không đổi tên hay thứ tự cột. "
                        + "Tòa và tầng ghi theo tên hoặc mã trong sheet \"Danh mục\".",
                List.of(
                        FacilityImportColumn.text("Mã phòng *", 14, true,
                                "Tối đa 30 ký tự; không trùng phòng đã có", "B2-305"),
                        FacilityImportColumn.text("Tòa *", 12, true, "Tên hoặc mã tòa trong Danh mục", "B2"),
                        FacilityImportColumn.text("Tầng *", 12, true,
                                "Tên hoặc ký hiệu tầng, phải thuộc tòa đã ghi", "Tầng 3"),
                        FacilityImportColumn.text("Loại phòng", 16, false, "Tự do, ví dụ loại theo số người", "Phòng 6 người"),
                        FacilityImportColumn.number("Sức chứa *", 11, true, "Số nguyên từ 1 đến 100", "6"),
                        FacilityImportColumn.choice("Giường tầng", 12, false, "Có hoặc Không; trống là Không", "Có",
                                "Có", "Không"),
                        FacilityImportColumn.number("Giá/tháng (VNĐ)", 15, false,
                                "Số không âm, không dấu phân cách; trống nếu chưa có giá", "850000"),
                        FacilityImportColumn.number("Diện tích (m²)", 13, false, "Số không âm, dùng dấu chấm cho phần lẻ",
                                "24.5"),
                        FacilityImportColumn.choice("Trạng thái", 15, false,
                                "Hoạt động, Trống hoặc Đang bảo trì; trống là Trống", "Trống",
                                "Hoạt động", "Trống", "Đang bảo trì"),
                        FacilityImportColumn.text("Ghi chú", 28, false, "Tùy chọn", "")),
                COMMON_REMARKS,
                List.of(CatalogScope.BUILDING, CatalogScope.FLOOR));
    }

    /** Mẫu nhập nhân viên. */
    private static FacilityTemplateSpec employees() {
        return new FacilityTemplateSpec(
                "Danh sách nhân viên",
                "MẪU NHẬP DANH SÁCH NHÂN VIÊN",
                "Cột có dấu * là bắt buộc. Nhập mỗi nhân viên một dòng, bắt đầu từ dòng 5; không đổi tên hay thứ tự cột. "
                        + "Mật khẩu để trống thì hệ thống tự sinh và chỉ hiển thị một lần sau khi nhập.",
                List.of(
                        FacilityImportColumn.text("Tên đăng nhập *", 16, true,
                                "Tối đa 100 ký tự; không đổi sau khi tạo", "nhanvien01"),
                        FacilityImportColumn.text("Họ và tên *", 24, true, "Tối đa 150 ký tự", "Trần Thị Bình"),
                        FacilityImportColumn.text("Email", 26, false, "Địa chỉ email hợp lệ, không trùng",
                                "binh.tt@example.edu.vn"),
                        FacilityImportColumn.text("Số điện thoại", 14, false, "Tối đa 20 ký tự; không trùng nhân viên khác",
                                "0901234567"),
                        FacilityImportColumn.text("Chức vụ *", 18, true, "Tối đa 100 ký tự", "Quản lý tòa"),
                        FacilityImportColumn.text("Phòng ban", 18, false, "Tối đa 100 ký tự", "Ban quản lý KTX"),
                        FacilityImportColumn.text("Ngày vào làm (dd/mm/yyyy)", 15, false, DATE_RULE, "01/08/2025"),
                        FacilityImportColumn.choice("Vai trò", 14, false,
                                "Nhân viên hoặc Quản trị viên; trống là Nhân viên", "Nhân viên",
                                "Nhân viên", "Quản trị viên"),
                        FacilityImportColumn.text("Tòa phụ trách", 16, false,
                                "Tên hoặc mã tòa, nhiều tòa phân cách bằng dấu ;", "B1;B2"),
                        FacilityImportColumn.text("Ngày sinh (dd/mm/yyyy)", 14, false, DATE_RULE, "12/03/1995"),
                        FacilityImportColumn.choice("Giới tính", 11, false, "Nam, Nữ hoặc Khác", "Nữ",
                                "Nam", "Nữ", "Khác"),
                        FacilityImportColumn.text("Địa chỉ", 28, false, "Tối đa 255 ký tự", "12 Nguyễn Trãi, Quận 5"),
                        FacilityImportColumn.text("Mật khẩu", 14, false,
                                "8–72 ký tự, chỉ dùng khi tạo mới; trống thì hệ thống tự sinh", "")),
                List.of(
                        COMMON_REMARKS.get(0),
                        COMMON_REMARKS.get(1),
                        COMMON_REMARKS.get(2),
                        "Mật khẩu tự sinh chỉ hiện một lần trong kết quả nhập; hãy lưu lại trước khi đóng. "
                                + "Đặt lại mật khẩu ở trang nhân viên.",
                        COMMON_REMARKS.get(3)),
                List.of(CatalogScope.BUILDING));
    }
}
