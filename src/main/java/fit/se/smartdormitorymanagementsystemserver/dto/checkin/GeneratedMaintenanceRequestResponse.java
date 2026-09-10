package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;

public record GeneratedMaintenanceRequestResponse(
        String id, String assetId, String assetName, String source, String status, String description) {

    public static GeneratedMaintenanceRequestResponse from(
            SupportMaintenanceRequest request, String assetId, String assetName) {
        return new GeneratedMaintenanceRequestResponse(
                request.getId(),
                assetId,
                assetName,
                request.getSource().toWireValue(),
                request.getStatus().name().toLowerCase(),
                request.getDescription());
    }
}
