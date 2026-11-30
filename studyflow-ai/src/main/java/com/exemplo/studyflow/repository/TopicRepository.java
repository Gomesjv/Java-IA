package com.exemplo.studyflow.repository;

import com.exemplo.studyflow.model.Topic;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TopicRepository extends JpaRepository<Topic, Long> {
}
