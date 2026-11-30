package com.exemplo.studyflow.dto;

import com.exemplo.studyflow.model.Priority;

public record AssessmentResponse(Priority priority, int estimatedMinutes, String reasoning) {}
