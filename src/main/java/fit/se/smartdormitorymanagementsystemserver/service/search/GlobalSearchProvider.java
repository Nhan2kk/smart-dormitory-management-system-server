package fit.se.smartdormitorymanagementsystemserver.service.search;

import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;

/** Một nhóm dữ liệu tham gia tìm kiếm nhanh; mỗi nhóm tự gọi service tìm kiếm sẵn có của nó. */
public interface GlobalSearchProvider {

    /** Khóa nhóm trả về cho frontend. */
    String type();

    /** Quyền cần có để thấy nhóm này. */
    String permission();

    /** Thứ tự hiển thị (nhỏ đứng trước). */
    int order();

    /** Tìm tối đa {@code limit} bản ghi khớp từ khóa. */
    GlobalSearchGroup search(String keyword, int limit);
}
