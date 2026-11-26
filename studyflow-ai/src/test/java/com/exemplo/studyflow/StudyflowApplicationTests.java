package com.exemplo.studyflow;

import com.exemplo.studyflow.model.StudyTopic;
import com.exemplo.studyflow.service.AiStudyService;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class StudyflowApplicationTests {

    private final AiStudyService aiStudyService = new AiStudyService();

    @Test
    void recommendsTheSoonestIncompleteTopic() {
        StudyTopic later = topic("Revisar história", LocalDate.now().plusDays(4), StudyTopic.Priority.ALTA);
        StudyTopic sooner = topic("Resolver exercícios", LocalDate.now().plusDays(1), StudyTopic.Priority.BAIXA);

        AiStudyService.StudyPlan plan = aiStudyService.createPlan(List.of(later, sooner));

        assertThat(plan.topicTitle()).isEqualTo("Resolver exercícios");
    }

    @Test
    void ignoresCompletedTopicsWhenBuildingAPlan() {
        StudyTopic completed = topic("Matéria concluída", LocalDate.now(), StudyTopic.Priority.ALTA);
        completed.setCompleted(true);

        AiStudyService.StudyPlan plan = aiStudyService.createPlan(List.of(completed));

        assertThat(plan.topicId()).isNull();
        assertThat(plan.headline()).isEqualTo("Tudo em dia!");
    }

    @Test
    void scheduleSplitsSessionsAndRespectsDailyLimitAndSelectedDays() {
        LocalDate today = LocalDate.now();
        StudyTopic topic = topic("Revisão completa", today.plusDays(7), StudyTopic.Priority.ALTA);
        topic.setEstimatedMinutes(175);

        AiStudyService.SchedulePlan schedule = aiStudyService.createSchedule(
                List.of(topic),
                120,
                Set.of(today.getDayOfWeek())
        );

        assertThat(schedule.days()).hasSize(2);
        assertThat(schedule.days()).allSatisfy(day -> {
            assertThat(day.date().getDayOfWeek()).isEqualTo(today.getDayOfWeek());
            assertThat(day.totalMinutes()).isLessThanOrEqualTo(120);
            assertThat(day.sessions()).allSatisfy(session ->
                    assertThat(session.minutes()).isLessThanOrEqualTo(50));
        });
        assertThat(schedule.days().stream().mapToInt(AiStudyService.DaySchedule::totalMinutes).sum())
                .isEqualTo(175);
    }

    @Test
    void scheduleReportsMinutesThatCannotFitBeforeTheDeadline() {
        StudyTopic topic = topic("Revisão urgente", LocalDate.now(), StudyTopic.Priority.ALTA);
        topic.setEstimatedMinutes(240);

        AiStudyService.SchedulePlan schedule = aiStudyService.createSchedule(
                List.of(topic),
                120,
                Set.of(LocalDate.now().getDayOfWeek())
        );

        assertThat(schedule.unscheduledTopics()).hasSize(1);
        assertThat(schedule.unscheduledTopics().get(0).remainingMinutes()).isEqualTo(120);
    }

    private StudyTopic topic(String title, LocalDate dueDate, StudyTopic.Priority priority) {
        StudyTopic topic = new StudyTopic();
        topic.setTitle(title);
        topic.setDueDate(dueDate);
        topic.setEstimatedMinutes(30);
        topic.setPriority(priority);
        return topic;
    }
}