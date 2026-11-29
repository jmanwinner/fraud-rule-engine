package za.co.winnaar.fraudengine;

import za.co.winnaar.fraudengine.config.FraudKafkaProperties;
import za.co.winnaar.fraudengine.controller.FraudAlertResponse;
import za.co.winnaar.fraudengine.controller.FraudCheckResponse;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * End-to-end coverage of the core flow: submitEvent -> evaluate -> persist -> retrieve,
 * plus the two error paths a client is most likely to hit (invalid payload,
 * duplicate submission), the velocity check counting through Redis, and events
 * arriving on the Kafka topic.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@SuppressWarnings("resource") // container lifecycle is managed by the Testcontainers extension
class FraudRuleEngineIntegrationTest {

    private static final String EVENTS_PATH = "/api/v1/transaction-events";

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16")
            .withDatabaseName("fraud_engine")
            .withUsername("fraud_engine")
            .withPassword("fraud_engine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    @Container
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.8.0");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @LocalServerPort
    private int port;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private FraudKafkaProperties kafkaProperties;

    @Autowired
    private ConsumerFactory<String, String> consumerFactory;

    @Value("${spring.security.user.name}")
    private String apiUsername;

    @Value("${spring.security.user.password}")
    private String apiPassword;

    private RestTestClient client;

    @BeforeEach
    void createAuthenticatedClient() {
        client = RestTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .defaultHeaders(headers -> headers.setBasicAuth(apiUsername, apiPassword))
                .build();
    }

    @Test
    void submittingHighValueEvent_isFlaggedPersistedAndRetrievable() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        FraudCheckResponse submitted = submit(highValuePayload(eventId, customerId))
                .expectStatus().isOk()
                .expectBody(FraudCheckResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(submitted).isNotNull();
        assertThat(submitted.flagged()).isTrue();
        assertThat(submitted.flags())
                .anyMatch(flag -> flag.ruleName().equals("HIGH_VALUE_TRANSACTION"));

        FraudAlertResponse retrieved = client.get()
                .uri(EVENTS_PATH + "/{eventId}", eventId)
                .exchange()
                .expectStatus().isOk()
                .expectBody(FraudAlertResponse.class)
                .returnResult()
                .getResponseBody();

        assertThat(retrieved).isNotNull();
        assertThat(retrieved.eventId()).isEqualTo(eventId);
        assertThat(retrieved.customerId()).isEqualTo(customerId);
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

        submit(invalidJson)
                .expectStatus().isBadRequest()
                .expectBody(String.class)
                .value(body -> assertThat(body).contains("eventId"));
    }

    @Test
    void submittingSameEventTwice_returns409OnSecondAttempt() {
        String payload = highValuePayload(UUID.randomUUID(), UUID.randomUUID());

        submit(payload).expectStatus().isOk();
        submit(payload).expectStatus().isEqualTo(409);
    }

    @Test
    void sixthEventInWindow_isFlaggedByVelocityCheck() {
        // Threshold is more than 5 in 10 minutes - the first 5 pass, the 6th trips it
        UUID customerId = UUID.randomUUID();
        FraudCheckResponse last = null;
        for (int i = 1; i <= 6; i++) {
            last = submit(highValuePayload(UUID.randomUUID(), customerId))
                    .expectStatus().isOk()
                    .expectBody(FraudCheckResponse.class)
                    .returnResult()
                    .getResponseBody();
            assertThat(last).isNotNull();

            if (i == 5) {
                assertThat(last.flags()).noneMatch(flag -> flag.ruleName().equals("VELOCITY_CHECK"));
            }
        }

        assertThat(last.flags()).anyMatch(flag -> flag.ruleName().equals("VELOCITY_CHECK"));
    }

    @Test
    void healthAndProbeEndpoints_areUp() {
        for (String path : new String[]{"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"}) {
            client.get().uri(path)
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody(String.class)
                    .value(body -> assertThat(body).as(path).contains("\"status\":\"UP\""));
        }
    }

    @Test
    void eventOnKafkaTopic_isEvaluatedAndAlertStored() {
        UUID eventId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        kafkaTemplate.send(kafkaProperties.topic(), customerId.toString(),
                highValuePayload(eventId, customerId));

        // The listener runs async - wait until the alert can be retrieved through the API
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> client.get()
                .uri(EVENTS_PATH + "/{eventId}", eventId)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value(body -> assertThat(body).contains("HIGH_VALUE_TRANSACTION")));
    }

    @Test
    void brokenMessageOnKafkaTopic_goesToDeadLetterTopic() {
        String key = UUID.randomUUID().toString();
        kafkaTemplate.send(kafkaProperties.topic(), key, "{\"eventId\": broken");

        // Own consumer group, so it reads the DLT from the start without touching the app's offsets
        try (Consumer<String, String> consumer = consumerFactory.createConsumer("dlt-check", null)) {
            consumer.subscribe(List.of(kafkaProperties.deadLetterTopic()));
            List<ConsumerRecord<String, String>> received = new ArrayList<>();

            await().pollInSameThread().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(received::add);
                assertThat(received).anyMatch(record -> key.equals(record.key()));
            });
        }
    }

    private RestTestClient.ResponseSpec submit(String jsonBody) {
        return client.post()
                .uri(EVENTS_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .body(jsonBody)
                .exchange();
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
}