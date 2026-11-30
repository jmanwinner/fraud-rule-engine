package za.co.winnaar.fraudengine.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.exception.GlobalExceptionHandler;
import za.co.winnaar.fraudengine.model.FraudAlert;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.service.FraudEvaluationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/transaction-events")
@Tag(name = "Transaction Events", description = "Ingests categorized transaction events and evaluates them for fraud")
// Error responses use ErrorResponse, not the method's return type - 401 comes from Spring Security with no body
@ApiResponse(responseCode = "401", description = "Missing or invalid credentials", content = @Content)
@ApiResponse(responseCode = "500", description = "Unexpected error",
        content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
public class TransactionEventController {

    private final FraudEvaluationService fraudEvaluationService;

    @PostMapping
    @Operation(
            summary = "Submit a categorized transaction event for fraud evaluation",
            description = "Runs the configured fraud rule set against the event synchronously " +
                    "and returns the evaluation outcome, including any triggered flags."
    )
    @ApiResponse(responseCode = "200", description = "Event evaluated successfully")
    @ApiResponse(responseCode = "400", description = "Event payload failed validation or is malformed",
            content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "An event with this eventId has already been processed",
            content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    public ResponseEntity<FraudCheckResponse> submitEvent(@Valid @RequestBody TransactionEvent event) {
        FraudCheckResult result = fraudEvaluationService.evaluate(event);
        return ResponseEntity.status(HttpStatus.OK).body(FraudCheckResponse.from(result));
    }

    @GetMapping("/{eventId}")
    @Operation(
            summary = "Retrieve the fraud alert for a specific event",
            description = "Returns the stored fraud alert for the given eventId, if one was raised."
    )
    @ApiResponse(responseCode = "200", description = "Fraud alert found")
    @ApiResponse(responseCode = "400", description = "eventId is not a valid UUID",
            content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    @ApiResponse(responseCode = "404", description = "No fraud alert exists for this eventId",
            content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    public ResponseEntity<FraudAlertResponse> getByEventId(
            @Parameter(description = "The eventId of the originally submitted transaction event")
            @PathVariable UUID eventId
    ) {
        FraudAlert alert = fraudEvaluationService.getByEventId(eventId);
        return ResponseEntity.ok(FraudAlertResponse.from(alert));
    }

    @GetMapping("/customers/{customerId}")
    @Operation(
            summary = "Retrieve paginated fraud alerts for a customer",
            description = "Returns all fraud alerts raised for the given customerId, most recent first by default."
    )
    @ApiResponse(responseCode = "200", description = "Page of fraud alerts")
    @ApiResponse(responseCode = "400", description = "customerId is not a valid UUID",
            content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class)))
    public ResponseEntity<Page<FraudAlertResponse>> getByCustomerId(
            @Parameter(description = "The customerId to look up fraud alerts for")
            @PathVariable UUID customerId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable
    ) {
        Page<FraudAlertResponse> page = fraudEvaluationService.getByCustomerId(customerId, pageable)
                .map(FraudAlertResponse::from);
        return ResponseEntity.ok(page);
    }
}