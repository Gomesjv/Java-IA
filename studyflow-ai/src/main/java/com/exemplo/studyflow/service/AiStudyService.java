package com.exemplo.studyflow.service;

import com.exemplo.studyflow.model.StudyTopic;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

@Service
public class AiStudyService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM");
    private static final int MAX_SESSION_MINUTES = 50;
    private static final int NO_DEADLINE_HORIZON_DAYS = 30;

    public StudyPlan createPlan(List<StudyTopic> topics) {
        Optional<StudyTopic> nextTopic = topics.stream()
                .filter(topic -> !topic.isCompleted())
                .min(Comparator
                        .comparing(StudyTopic::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(StudyTopic::getPriority));

        if (nextTopic.isEmpty()) {
            return new StudyPlan(
                    "Tudo em dia!",
                    "Adicione uma nova tarefa de estudo para montar seu próximo plano.",
                    null,
                    null,
                    0
            );
        }

        StudyTopic topic = nextTopic.get();
        String detail = topic.getDueDate() == null
                ? "Sem prazo definido. Uma sessão focada já ajuda a avançar."
                : dueDateGuidance(topic.getDueDate());

        return new StudyPlan(
                "Seu próximo foco: " + topic.getTitle(),
                detail + " Separe " + topic.getEstimatedMinutes() + " minutos para essa sessão.",
                topic.getId(),
                topic.getTitle(),
                topic.getEstimatedMinutes()
        );
    }

    public SchedulePlan createSchedule(List<StudyTopic> topics, int minutesPerDay, Set<DayOfWeek> studyDays) {
        if (minutesPerDay < 15 || minutesPerDay > 720) {
            throw new IllegalArgumentException("O tempo diário deve ficar entre 15 e 720 minutos.");
        }
        if (studyDays == null || studyDays.isEmpty()) {
            throw new IllegalArgumentException("Selecione pelo menos um dia para estudar.");
        }

        LocalDate today = LocalDate.now();
        LocalDate noDeadlineHorizon = today.plusDays(NO_DEADLINE_HORIZON_DAYS);
        Map<LocalDate, Integer> remainingCapacity = new HashMap<>();
        Map<LocalDate, List<StudySession>> sessionsByDay = new TreeMap<>();
        List<UnscheduledTopic> unscheduledTopics = new ArrayList<>();
        Comparator<StudyTopic> topicOrder = Comparator
                .comparing(StudyTopic::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(StudyTopic::getPriority);

        List<StudyTopic> pendingTopics = topics.stream()
                .filter(topic -> !topic.isCompleted())
                .sorted(topicOrder)
                .toList();

        for (StudyTopic topic : pendingTopics) {
            LocalDate deadline = topic.getDueDate() == null
                    ? noDeadlineHorizon
                    : topic.getDueDate().isBefore(today) ? today : topic.getDueDate();
            int remainingMinutes = topic.getEstimatedMinutes();

            for (LocalDate day = today; !day.isAfter(deadline) && remainingMinutes > 0; day = day.plusDays(1)) {
                if (!studyDays.contains(day.getDayOfWeek())) {
                    continue;
                }

                int capacity = remainingCapacity.getOrDefault(day, minutesPerDay);
                while (capacity > 0 && remainingMinutes > 0) {
                    int sessionMinutes = Math.min(MAX_SESSION_MINUTES, Math.min(capacity, remainingMinutes));
                    sessionsByDay.computeIfAbsent(day, ignored -> new ArrayList<>())
                            .add(new StudySession(topic.getId(), topic.getTitle(), topic.getSubject(), sessionMinutes));
                    capacity -= sessionMinutes;
                    remainingMinutes -= sessionMinutes;
                }
                remainingCapacity.put(day, capacity);
            }

            if (remainingMinutes > 0) {
                String reason;
                if (topic.getDueDate() == null) {
                    reason = "Não coube nos próximos " + NO_DEADLINE_HORIZON_DAYS + " dias.";
                } else if (topic.getDueDate().isBefore(today)) {
                    reason = "Prazo vencido; não há espaço suficiente hoje.";
                } else {
                    reason = "Não há tempo suficiente antes do prazo.";
                }
                unscheduledTopics.add(new UnscheduledTopic(
                        topic.getId(),
                        topic.getTitle(),
                        remainingMinutes,
                        reason
                ));
            }
        }

        List<DaySchedule> days = sessionsByDay.entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .map(entry -> new DaySchedule(
                        entry.getKey(),
                        entry.getValue(),
                        entry.getValue().stream().mapToInt(StudySession::minutes).sum()
                ))
                .toList();

        return new SchedulePlan(days, unscheduledTopics, minutesPerDay, EnumSet.copyOf(studyDays));
    }

    private String dueDateGuidance(LocalDate dueDate) {
        if (dueDate.isBefore(LocalDate.now())) {
            return "Esta tarefa está atrasada (prazo " + dueDate.format(DATE_FORMAT) + ").";
        }
        if (dueDate.isEqual(LocalDate.now())) {
            return "O prazo é hoje.";
        }
        return "Prazo em " + dueDate.format(DATE_FORMAT) + ".";
    }

    public record StudyPlan(
            String headline,
            String detail,
            Long topicId,
            String topicTitle,
            int suggestedMinutes
    ) {
    }

    public record StudySession(Long topicId, String title, String subject, int minutes) {
    }

    public record DaySchedule(LocalDate date, List<StudySession> sessions, int totalMinutes) {
    }

    public record UnscheduledTopic(Long topicId, String title, int remainingMinutes, String reason) {
    }

    public record SchedulePlan(
            List<DaySchedule> days,
            List<UnscheduledTopic> unscheduledTopics,
            int minutesPerDay,
            Set<DayOfWeek> studyDays
    ) {
    }
}