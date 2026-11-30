package com.exemplo.studyflow.controller;

import com.exemplo.studyflow.dto.AssessmentResponse;
import com.exemplo.studyflow.model.Priority;
import com.exemplo.studyflow.model.Topic;
import com.exemplo.studyflow.repository.TopicRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private static final Logger log = LoggerFactory.getLogger(AssistantController.class);
    private final TopicRepository repository;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${studyflow.ai.api-key:}")
    private String apiKey;

    @Value("${studyflow.ai.model:gemini-3.5-flash-lite}")
    private String model;

    public AssistantController(TopicRepository repository) {
        this.repository = repository;
    }

    @PostMapping("/assess")
    public AssessmentResponse assess(@RequestBody Map<String, Object> request) {
        String title = String.valueOf(request.getOrDefault("title", "")).toLowerCase();
        String description = String.valueOf(request.getOrDefault("description", "")).toLowerCase();
        String text = title + " " + description;

        Priority priority = text.contains("prova") || text.contains("trabalho")
                || text.contains("final") || text.contains("urgente")
                ? Priority.ALTA : text.contains("revis") || text.contains("exerc")
                ? Priority.MEDIA : Priority.BAIXA;

        int estimatedMinutes = text.contains("prova") || text.contains("trabalho")
                ? 50 : text.contains("revis")
                ? 40 : 30;

        String reasoning = priority == Priority.ALTA
                ? "Esta tarefa parece exigir maior prioridade. Reserve sessões concentradas e avance antes dos demais itens."
                : "Separe um bloco curto de estudo, faça uma pausa e ajuste o tempo conforme seu progresso.";

        if (apiKey == null || apiKey.isBlank()) {
            return new AssessmentResponse(priority, estimatedMinutes, reasoning);
        }

        try {
            String prompt = """
                    Analise esta tarefa de estudos e responda APENAS com JSON válido:
                    {"priority":"ALTA|MEDIA|BAIXA","estimatedMinutes":numero entre 15 e 720,"reasoning":"texto curto em português"}
                    Tarefa: %s
                    Descrição: %s
                    Matéria: %s
                    Prazo: %s
                    """.formatted(title, description,
                    String.valueOf(request.getOrDefault("subject", "Geral")),
                    String.valueOf(request.getOrDefault("dueDate", "")));

            Map<String, Object> geminiRequest = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(Map.of("text", prompt)))));
            String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + model + ":generateContent?key=" + apiKey;
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(geminiRequest)))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(response.body());
                String jsonText = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText();
                jsonText = jsonText.trim();
                if (jsonText.startsWith("```")) {
                    jsonText = jsonText.replaceFirst("^```(?:json)?", "").replaceFirst("```$", "").trim();
                }
                JsonNode assessment = objectMapper.readTree(jsonText);
                Priority geminiPriority = Priority.valueOf(assessment.path("priority").asText("MEDIA").toUpperCase());
                int geminiMinutes = assessment.path("estimatedMinutes").asInt(estimatedMinutes);
                geminiMinutes = Math.max(15, Math.min(720, geminiMinutes));
                String geminiReasoning = assessment.path("reasoning").asText(reasoning);
                return new AssessmentResponse(geminiPriority, geminiMinutes, geminiReasoning);
            }
        } catch (Exception exception) {
            log.warn("Falha ao consultar o Gemini; usando avaliação local.", exception);
        }

        return new AssessmentResponse(priority, estimatedMinutes, reasoning);
    }

    @GetMapping("/plan")
    public Map<String, String> plan() {
        List<Topic> pending = repository.findAll().stream()
                .filter(topic -> !topic.isCompleted())
                .sorted(Comparator.comparing(Topic::getDueDate,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(topic -> priorityRank(topic.getPriority())))
                .toList();

        if (pending.isEmpty()) {
            return Map.of(
                    "headline", "Tudo em dia por aqui!",
                    "detail", "Adicione uma nova tarefa quando estiver pronto para continuar.");
        }

        Topic next = pending.get(0);
        return Map.of(
                "headline", "Comece por: " + next.getTitle(),
                "detail", "Prioridade " + priorityLabel(next.getPriority())
                        + " e aproximadamente " + next.getEstimatedMinutes() + " minutos.");
    }

    @GetMapping("/schedule")
    public ScheduleResponse schedule(
            @RequestParam(defaultValue = "120") int minutesPerDay,
            @RequestParam(required = false) List<DayOfWeek> studyDays) {
        int dailyLimit = Math.max(15, Math.min(minutesPerDay, 720));
        EnumSet<DayOfWeek> allowedDays = studyDays == null || studyDays.isEmpty()
                ? EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
                : EnumSet.copyOf(studyDays);

        List<Topic> pending = repository.findAll().stream()
                .filter(topic -> !topic.isCompleted())
                .sorted(Comparator.comparing(Topic::getDueDate,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(topic -> priorityRank(topic.getPriority())))
                .toList();

        List<ScheduleDay> days = new ArrayList<>();
        List<UnscheduledTopic> unscheduled = new ArrayList<>();
        LocalDate date = LocalDate.now();
        int topicIndex = 0;
        int remainingTopics = pending.size();
        Map<Long, Integer> remainingByTopic = new HashMap<>();
        for (Topic topic : pending) {
            remainingByTopic.put(topic.getId(), topic.getEstimatedMinutes() > 0
                    ? topic.getEstimatedMinutes() : 30);
        }

        for (int horizon = 0; horizon < 365 && remainingTopics > 0; horizon++) {
            LocalDate current = date.plusDays(horizon);
            if (!allowedDays.contains(current.getDayOfWeek())) continue;

            int available = dailyLimit;
            List<ScheduleSession> sessions = new ArrayList<>();

            while (topicIndex < pending.size()) {
                Topic topic = pending.get(topicIndex);
                int remaining = remainingByTopic.get(topic.getId());

                int sessionMinutes = Math.min(50, Math.min(remaining, available));
                if (sessionMinutes <= 0) break;

                sessions.add(new ScheduleSession(topic.getTitle(), topic.getSubject(), sessionMinutes));
                available -= sessionMinutes;
                remaining -= sessionMinutes;
                remainingByTopic.put(topic.getId(), remaining);

                if (remaining <= 0) {
                    topicIndex++;
                    remainingTopics--;
                } else {
                    break;
                }
            }

            if (!sessions.isEmpty()) {
                days.add(new ScheduleDay(current.toString(),
                        dailyLimit - available,
                        sessions));
            }
        }

        if (topicIndex < pending.size()) {
            for (int i = topicIndex; i < pending.size(); i++) {
                Topic topic = pending.get(i);
                int remaining = remainingByTopic.get(topic.getId());
                unscheduled.add(new UnscheduledTopic(topic.getId(), topic.getTitle(),
                        "Não coube no limite de um ano.", remaining));
            }
        }

        return new ScheduleResponse(days, unscheduled);
    }

    private int priorityRank(Priority priority) {
        return priority == Priority.ALTA ? 0 : priority == Priority.MEDIA ? 1 : 2;
    }

    private String priorityLabel(Priority priority) {
        return priority == Priority.ALTA ? "Alta" : priority == Priority.MEDIA ? "Média" : "Baixa";
    }

    public record ScheduleResponse(List<ScheduleDay> days, List<UnscheduledTopic> unscheduledTopics) {}
    public record ScheduleDay(String date, int totalMinutes, List<ScheduleSession> sessions) {}
    public record ScheduleSession(String title, String subject, int minutes) {}
    public record UnscheduledTopic(Long id, String title, String reason, int remainingMinutes) {}
}
