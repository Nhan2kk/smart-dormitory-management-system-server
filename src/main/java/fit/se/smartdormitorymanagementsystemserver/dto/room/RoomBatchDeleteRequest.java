package fit.se.smartdormitorymanagementsystemserver.dto.room;
import jakarta.validation.constraints.*;
import java.util.List;
public record RoomBatchDeleteRequest(@NotEmpty @Size(max = 100) List<@NotBlank String> ids) {}
