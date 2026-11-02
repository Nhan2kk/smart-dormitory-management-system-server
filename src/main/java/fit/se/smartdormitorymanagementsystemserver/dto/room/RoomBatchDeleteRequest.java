package fit.se.smartdormitorymanagementsystemserver.dto.room;
import jakarta.validation.constraints.*;
import java.util.List;
/** Danh sách id phòng cần xóa (tối đa 100). */
public record RoomBatchDeleteRequest(@NotEmpty @Size(max = 100) List<@NotBlank String> ids) {}
