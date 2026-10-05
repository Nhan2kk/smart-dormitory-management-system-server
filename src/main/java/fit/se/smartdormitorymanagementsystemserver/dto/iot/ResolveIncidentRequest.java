package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentVerdict;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResolveIncidentRequest {
    @NotBlank(message = "resolutionNote không được để trống")
    private String resolutionNote;

    /** Kết luận bắt buộc: sự cố thật / báo nhầm / không xác định. */
    @NotNull(message = "verdict không được để trống")
    private IotIncidentVerdict verdict;
}
