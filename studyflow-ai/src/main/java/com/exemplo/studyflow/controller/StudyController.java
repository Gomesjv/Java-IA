package com.exemplo.studyflow.controller;

import com.exemplo.studyflow.model.StudyTopic;
import com.exemplo.studyflow.repository.StudyTopicRepository;
import com.exemplo.studyflow.service.AiStudyService;
import com.exemplo.studyflow.service.AiTaskAssessmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
public class StudyController {

    private final StudyTopicRepository repository;
    private final AiStudyService aiStudyService;
    private final AiTaskAssessmentService aiTaskAssessmentService;

    public StudyController(
            StudyTopicRepository repository,
            AiStudyService aiStudyService,
            AiTaskAssessmentService aiTaskAssessmentService
    ) {
        this.repository = repository;
        this.aiStudyService = aiStudyService;
        this.aiTaskAssessmentService = aiTaskAssessmentService;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("priorities", StudyTopic.Priority.values());
        return "index";
    }

    @ResponseBody
    @GetMapping("/api/topics")
    public List<StudyTopic> getTopics() {
        return repository.findAll();
    }

    @ResponseBody
    @PostMapping("/api/topics")
    public ResponseEntity<StudyTopic> createTopic(@Valid @RequestBody StudyTopic topic) {
        topic.setId(null);
        topic.setCreatedAt(null);
        return ResponseEntity.status(HttpStatus.CREATED).body(repository.save(topic));
    }

    @ResponseBody
    @PutMapping("/api/topics/{id}")
    public StudyTopic updateTopic(@PathVariable Long id, @Valid @RequestBody StudyTopic input) {
        StudyTopic topic = findTopic(id);
        topic.setTitle(input.getTitle());
        topic.setDescription(input.getDescription());
        topic.setSubject(input.getSubject());
        topic.setDueDate(input.getDueDate());
        topic.setEstimatedMinutes(input.getEstimatedMinutes());
        topic.setPriority(input.getPriority());
        topic.setCompleted(input.isCompleted());
        return repository.save(topic);
    }

    @ResponseBody
    @PatchMapping("/api/topics/{id}/completion")
    public StudyTopic updateCompletion(@PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        Boolean completed = body.get("completed");
        if (completed == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe se a tarefa foi concluída.");
        }
        StudyTopic topic = findTopic(id);
        topic.setCompleted(completed);
        return repository.save(topic);
    }

    @ResponseBody
    @DeleteMapping("/api/topics/{id}")
    public ResponseEntity<Void> deleteTopic(@PathVariable Long id) {
        repository.delete(findTopic(id));
        return ResponseEntity.noContent().build();
    }

    @ResponseBody
    @GetMapping("/api/assistant/plan")
    public AiStudyService.StudyPlan getStudyPlan() {
        return aiStudyService.createPlan(repository.findAll());
    }

    @ResponseBody
    @GetMapping("/api/assistant/schedule")
    public AiStudyService.SchedulePlan getStudySchedule(
            @RequestParam(defaultValue = "120") int minutesPerDay,
            @RequestParam(required = false) List<DayOfWeek> studyDays
    ) {
        Set<DayOfWeek> selectedDays = studyDays == null
                ? EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)
                : EnumSet.noneOf(DayOfWeek.class);
        if (studyDays != null) {
            selectedDays.addAll(studyDays);
        }
        try {
            return aiStudyService.createSchedule(repository.findAll(), minutesPerDay, selectedDays);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
    }

    @ResponseBody
    @PostMapping("/api/assistant/assess")
    public AiTaskAssessmentService.Assessment assessTask(@Valid @RequestBody TaskAssessmentRequest request) {
        return aiTaskAssessmentService.assess(
                request.title(),
                request.description(),
                request.subject(),
                request.dueDate()
        );
    }

    private StudyTopic findTopic(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tarefa não encontrada."));
    }

    public record TaskAssessmentRequest(
            @NotBlank(message = "Informe o nome da tarefa.")
            @Size(max = 120, message = "O nome deve ter no máximo 120 caracteres.")
            String title,
            @Size(max = 500, message = "A descrição deve ter no máximo 500 caracteres.")
            String description,
            @Size(max = 50, message = "A matéria deve ter no máximo 50 caracteres.")
            String subject,
            @NotNull(message = "Informe a data de entrega.")
            LocalDate dueDate
    ) {
    }
}

@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(" "));
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }
}