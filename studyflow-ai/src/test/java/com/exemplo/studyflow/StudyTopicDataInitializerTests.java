package com.exemplo.studyflow;

import com.exemplo.studyflow.repository.StudyTopicRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:studyflow-seed-test;DB_CLOSE_DELAY=-1")
class StudyTopicDataInitializerTests {

    @Autowired
    private StudyTopicRepository repository;

    @Test
    void seedsExactlyTwoDetailedTasksIntoAnEmptyDatabase() {
        assertThat(repository.findAll())
                .hasSize(2)
                .allSatisfy(topic -> assertThat(topic.getDescription()).hasSizeGreaterThan(100));
    }
}
