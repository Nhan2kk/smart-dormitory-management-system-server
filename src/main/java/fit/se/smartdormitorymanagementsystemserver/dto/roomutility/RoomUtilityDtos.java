package fit.se.smartdormitorymanagementsystemserver.dto.roomutility;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class RoomUtilityDtos {
  private RoomUtilityDtos() {}

  public record PaymentStatus(
      String billStatus, String attemptStatus, Instant qrExpiresAt, Instant serverTime) {}

  public record Id(@NotBlank String id) {}

  public record RoomId(@NotBlank String roomId) {}

  public record Assignment(
      @NotBlank String roomId,
      @NotBlank String studentId,
      boolean confirmReplacement,
      String expectedRepresentativeId) {
    public Assignment(String roomId, String studentId) {
      this(roomId, studentId, false, null);
    }
  }

  public record Confirmation(@NotBlank String roomId, @NotBlank String note) {}

  public record ScheduleInput(
      @Min(1) @Max(31) int closeDay,
      @Min(0) @Max(23) int closeHour,
      @Min(1) @Max(60) int paymentDays,
      @Min(0) @Max(23) int dueHour,
      boolean automaticIssue,
      @NotNull Instant effectiveFrom) {}

  public record Schedule(
      String id,
      int closeDay,
      int closeHour,
      int paymentDays,
      int dueHour,
      boolean automaticIssue,
      Instant effectiveFrom) {}

  public record Member(String id, String name) {}

  public record Account(
      String roomId,
      String roomCode,
      String representativeId,
      String representativeName,
      String proposedRepresentativeId,
      List<Member> members,
      Instant lastClosedAt,
      Instant debtConfirmedAt,
      String debtResolution) {}

  public record Initialize(@NotBlank String roomId, @NotNull Instant from) {}

  public record Issue(@NotBlank String roomId, @NotNull Instant to, boolean finalSettlement) {}

  public record Search(String roomId, boolean debtOnly) {}

  public record Bill(
      String id,
      String roomId,
      String roomCode,
      Instant periodFrom,
      Instant periodTo,
      Instant dueAt,
      String representativeId,
      String representativeName,
      BigDecimal electricityKwh,
      BigDecimal waterM3,
      BigDecimal amount,
      String status,
      Instant paidAt,
      boolean canPay,
      String pricingSnapshot,
      boolean finalSettlement) {}

  public record Preview(
      Account account,
      Instant from,
      Instant to,
      Instant dueAt,
      BigDecimal electricityKwh,
      BigDecimal waterM3,
      BigDecimal amount,
      String pricingSnapshot) {}

  public record Handover(
      String id,
      String previousRepresentativeId,
      String representativeId,
      String actorId,
      String action,
      Instant createdAt) {}
}
