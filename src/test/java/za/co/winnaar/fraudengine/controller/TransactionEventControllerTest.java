package za.co.winnaar.fraudengine.controller;

import za.co.winnaar.fraudengine.service.FraudEvaluationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web layer tests for TransactionEventController.
 * Service is mocked - no database or Docker needed.
 */

@WebMvcTest(TransactionEventController.class)
class TransactionEventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private FraudEvaluationService fraudEvaluationService;

    @Test
    void sizeAboveMax_isCappedTo100() throws Exception {
        UUID customerId = UUID.randomUUID();
        when(fraudEvaluationService.getByCustomerId(eq(customerId), any(Pageable.class)))
                .thenAnswer(invocation -> new PageImpl<>(List.of(), invocation.getArgument(1), 0));

        mockMvc.perform(get("/api/v1/transaction-events/customers/" + customerId).param("size", "1000000"))
                .andExpect(status().isOk());

        // Spring caps the requested size before it reaches the service
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(fraudEvaluationService).getByCustomerId(eq(customerId), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }
}
