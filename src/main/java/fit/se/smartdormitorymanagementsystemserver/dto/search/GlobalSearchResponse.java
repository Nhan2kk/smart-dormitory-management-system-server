package fit.se.smartdormitorymanagementsystemserver.dto.search;

import java.util.List;

/** Kết quả tìm kiếm nhanh: chỉ gồm các nhóm người dùng có quyền xem và có kết quả. */
public record GlobalSearchResponse(String keyword, List<GlobalSearchGroup> groups) {}
