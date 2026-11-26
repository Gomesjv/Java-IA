package com.exemplo.studyflow.service;

import com.exemplo.studyflow.model.StudyTopic;
import com.exemplo.studyflow.repository.StudyTopicRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class StudyTopicDataInitializer implements CommandLineRunner {

    private final StudyTopicRepository repository;

    public StudyTopicDataInitializer(StudyTopicRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (repository.count() > 0) {
            return;
        }

        LocalDate today = LocalDate.now();
        repository.saveAll(List.of(
                topic("Resolver lista de integrais por substituição",
                        "Revise a regra de substituição e resolva os exercícios 1 a 12 mostrando cada etapa. Em cada questão, indique a escolha de u e de du, simplifique a integral e confira o resultado derivando a resposta. Marque os exercícios em que teve dúvida para revisar depois.",
                        "Cálculo", today.plusDays(1), 60, StudyTopic.Priority.ALTA),
                topic("Revisar biologia celular com questões ativas",
                        "Estude a função das principais organelas, transporte passivo e ativo pela membrana e as etapas da respiração celular. Faça uma tabela comparativa curta, tente explicar cada conceito sem consultar o material e responda 15 questões. Corrija os erros anotando o conceito que precisa reforçar.",
                        "Biologia", today.plusDays(2), 50, StudyTopic.Priority.ALTA)
        ));
    }

    private StudyTopic topic(
            String title,
            String description,
            String subject,
            LocalDate dueDate,
            int estimatedMinutes,
            StudyTopic.Priority priority
    ) {
        StudyTopic topic = new StudyTopic();
        topic.setTitle(title);
        topic.setDescription(description);
        topic.setSubject(subject);
        topic.setDueDate(dueDate);
        topic.setEstimatedMinutes(estimatedMinutes);
        topic.setPriority(priority);
        return topic;
    }
}
