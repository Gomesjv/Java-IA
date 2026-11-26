package com.exemplo.studyflow.repository;

import com.exemplo.studyflow.model.StudyTopic;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyTopicRepository extends JpaRepository<StudyTopic, Long> {
}