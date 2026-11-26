package com.exemplo.studyflow;

import com.exemplo.studyflow.service.AiTaskAssessmentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiTaskAssessmentServiceTests {

    @Test
    void reportsMissingApiKeyInsteadOfInventingAnAssessment() {
        AiTaskAssessmentService service = new AiTaskAssessmentService(
                RestClient.builder(),
                new ObjectMapper(),
                "",
                "gemini-3.5-flash-lite"
        );

        assertThatThrownBy(() -> service.assess("Revisar matemática", "", "Matemática", LocalDate.now()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("GEMINI_API_KEY")
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }
}
