package za.co.winnaar.fraudengine.controller;

import za.co.winnaar.fraudengine.config.SecurityConfig;
import za.co.winnaar.fraudengine.service.FraudEvaluationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web layer tests for TransactionEventController.
 * Service is mocked - no database or Docker needed. user() stands in for a logged in caller.
 */

@WebMvcTest(TransactionEventController.class)
@Import(SecurityConfig.class)
class TransactionEventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FraudEvaluationService fraudEvaluationService;

    @Test
    void sizeAboveMax_isCappedTo100() throws Exception {
        UUID customerId = UUID.randomUUID();
        when(fraudEvaluationService.getByCustomerId(eq(customerId), any(Pageable.class)))
                .thenAnswer(invocation -> new PageImpl<>(List.of(), invocation.getArgument(1), 0));

        mockMvc.perform(get("/api/v1/transaction-events/customers/" + customerId).param("size", "1000000").with(user("test")))
                .andExpect(status().isOk());

        // Spring caps the requested size before it reaches the service
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(fraudEvaluationService).getByCustomerId(eq(customerId), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void unexpectedError_returns500WithoutInternals() throws Exception {
        UUID eventId = UUID.randomUUID();
        when(fraudEvaluationService.getByEventId(eventId))
                .thenThrow(new IllegalStateException("connection to db-host-01 refused"));

        mockMvc.perform(get("/api/v1/transaction-events/" + eventId).with(user("test")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Something went wrong processing the request"))
                .andExpect(content().string(not(containsString("db-host-01"))));
    }

    @Test
    void invalidUuidInPath_stillReturns400() throws Exception {
        // Make sure the catch-all doesn't turn client errors into 500s
        mockMvc.perform(get("/api/v1/transaction-events/not-a-uuid").with(user("test")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void noCredentials_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/transaction-events/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(fraudEvaluationService);
    }
}
