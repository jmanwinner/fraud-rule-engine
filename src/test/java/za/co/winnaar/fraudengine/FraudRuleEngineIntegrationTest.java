package za.co.winnaar.fraudengine;

import za.co.winnaar.fraudengine.controller.FraudAlertResponse;
import za.co.winnaar.fraudengine.controller.FraudCheckResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.support.BasicAuthenticationInterceptor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end coverage of the core flow: submitEvent -> evaluate -> persist -> retrieve,
 * plus the two error paths a client is most likely to hit (invalid payload,
 * duplicate submission), and the velocity check counting through Redis.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@Testcontainers
class FraudRuleEngineIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("fraud_engine")
            .withUsername("fraud_engine")
            .withPassword("fraud_engine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Value("${spring.security.user.name}")
    private String apiUsername;

    @Value("${spring.security.user.password}")
    private String apiPassword;

    @BeforeEach
    void authenticateRequests() {
        restTemplate.getRestTemplate().setInterceptors(
                List.of(new BasicAuthenticationInterceptor(apiUsername, apiPassword)));
    }

    @Test
    void submittingHighValueEvent_isFlaggedPersistedAndRetrievable() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        ResponseEntity<FraudCheckResponse> submitResponse = restTemplate.postForEntity(
                url("/api/v1/transaction-events"),
                jsonRequest(highValuePayload(eventId, customerId)),
                FraudCheckResponse.class
        );

        assertThat(submitResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(submitResponse.getBody()).isNotNull();
        assertThat(submitResponse.getBody().flagged()).isTrue();
        assertThat(submitResponse.getBody().flags())
                .anyMatch(flag -> flag.ruleName().equals("HIGH_VALUE_TRANSACTION"));

        ResponseEntity<FraudAlertResponse> getResponse = restTemplate.getForEntity(
                url("/api/v1/transaction-events/" + eventId),
                FraudAlertResponse.class
        );

        assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(getResponse.getBody()).isNotNull();
        assertThat(getResponse.getBody().eventId()).isEqualTo(eventId);
        assertThat(getResponse.getBody().customerId()).isEqualTo(customerId);
    }

    @Test
    void submittingInvalidPayload_returns400WithFieldErrors() {
        String invalidJson = """
                {
                  "customerId": "%s",
                  "transactionId": "txn_missing_event_id",
                  "timestamp": "%s",
                  "amount": 100.00,
                  "currency": "ZAR",
                  "category": "GROCERIES",
                  "merchant": { "name": "Pick n Pay", "mcc": "5411" },
                  "location": { "country": "ZA", "city": "Cape Town", "latitude": -33.9249, "longitude": 18.4241 },
                  "paymentMethod": "CARD",
                  "cardLast4": "1234"
                }
                """.formatted(UUID.randomUUID(), Instant.now());

        ResponseEntity<String> response = restTemplate.postForEntity(
                url("/api/v1/transaction-events"),
                jsonRequest(invalidJson),
                String.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("eventId");
    }

    @Test
    void submittingSameEventTwice_returns409OnSecondAttempt() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String payload = highValuePayload(eventId, customerId);

        ResponseEntity<FraudCheckResponse> first = restTemplate.postForEntity(
                url("/api/v1/transaction-events"), jsonRequest(payload), FraudCheckResponse.class);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> second = restTemplate.postForEntity(
                url("/api/v1/transaction-events"), jsonRequest(payload), String.class);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void sixthEventInWindow_isFlaggedByVelocityCheck() {
        // Threshold is more than 5 in 10 minutes - the first 5 pass, the 6th trips it
        UUID customerId = UUID.randomUUID();
        FraudCheckResponse last = null;
        for (int i = 1; i <= 6; i++) {
            ResponseEntity<FraudCheckResponse> response = restTemplate.postForEntity(
                    url("/api/v1/transaction-events"),
                    jsonRequest(highValuePayload(UUID.randomUUID(), customerId)),
                    FraudCheckResponse.class);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            last = response.getBody();

            if (i == 5) {
                assertThat(last.flags()).noneMatch(flag -> flag.ruleName().equals("VELOCITY_CHECK"));
            }
        }

        assertThat(last.flags()).anyMatch(flag -> flag.ruleName().equals("VELOCITY_CHECK"));
    }

    @Test
    void healthAndProbeEndpoints_areUp() {
        for (String path : new String[]{"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            ResponseEntity<String> response = restTemplate.getForEntity(url(path), String.class);

            assertThat(response.getStatusCode()).as(path).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).as(path).contains("\"status\":\"UP\"");
        }
    }

    private String highValuePayload(UUID eventId, UUID customerId) {
        return """
                {
                  "eventId": "%s",
                  "customerId": "%s",
                  "transactionId": "txn_%s",
                  "timestamp": "%s",
                  "amount": 200000.00,
                  "currency": "ZAR",
                  "category": "ELECTRONICS",
                  "merchant": { "name": "Incredible Connection", "mcc": "5732" },
                  "location": { "country": "ZA", "city": "Johannesburg", "latitude": -26.2041, "longitude": 28.0473 },
                  "paymentMethod": "CARD",
                  "cardLast4": "4242"
                }
                """.formatted(eventId, customerId, UUID.randomUUID(), Instant.now());
    }

    private HttpEntity<String> jsonRequest(String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private String url(String path) {
        return "http://localhost:%d%s".formatted(port, path);
    }
}