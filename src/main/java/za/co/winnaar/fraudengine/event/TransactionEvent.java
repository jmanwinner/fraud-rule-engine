package za.co.winnaar.fraudengine.event;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.DecimalMax;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionEvent(

        @NotNull(message = "eventId is required")
        UUID eventId,

        @NotNull(message = "customerId is required")
        UUID customerId,

        @NotBlank(message = "transactionId is required")
        String transactionId,

        @NotNull(message = "timestamp is required")
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        Instant timestamp,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be positive")
        BigDecimal amount,

        @NotBlank(message = "currency is required")
        @Pattern(regexp = "[A-Z]{3}", message = "currency must be a 3-letter ISO 4217 code, e.g. ZAR")
        String currency,

        @NotBlank(message = "category is required")
        String category,

        @Valid
        @NotNull(message = "merchant is required")
        Merchant merchant,

        @Valid
        @NotNull(message = "location is required")
        Location location,

        @NotBlank(message = "paymentMethod is required")
        String paymentMethod,

        @Pattern(regexp = "\\d{4}", message = "cardLast4 must be exactly 4 digits")
        String cardLast4
) {
    public record Merchant(
            @NotBlank(message = "merchant name is required")
            String name,

            @NotBlank(message = "merchant mcc is required")
            @Pattern(regexp = "\\d{4}", message = "merchant mcc must be exactly 4 digits")
            String mcc
    ) {}

    public record Location(
            @NotBlank(message = "country is required")
            @Pattern(regexp = "[A-Z]{2}", message = "country must be a 2-letter ISO 3166-1 alpha-2 code, e.g. ZA")
            String country,

            @NotBlank(message = "city is required")
            String city,

            @NotNull(message = "latitude is required")
            @DecimalMin(value = "-90.0") @DecimalMax(value = "90.0")
            Double latitude,

            @NotNull(message = "longitude is required")
            @DecimalMin(value = "-180.0") @DecimalMax(value = "180.0")
            Double longitude
    ) {}
}