package com.exemplo.studyflow.dto;

import com.exemplo.studyflow.model.Priority;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record TopicRequest(
        @NotBlank @Size(max = 120) String title,
        @Size(max = 500) String description,
        @Size(max = 50) String subject,
        LocalDate dueDate,
        Priority priority,
        @Min(15) @Max(720) Integer estimatedMinutes
) {}
