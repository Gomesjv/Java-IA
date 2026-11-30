package com.exemplo.studyflow.controller;

import com.exemplo.studyflow.dto.TopicRequest;
import com.exemplo.studyflow.model.Topic;
import com.exemplo.studyflow.repository.TopicRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/topics")
public class TopicController {
    private final TopicRepository repository;

    public TopicController(TopicRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<Topic> findAll() {
        return repository.findAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Topic create(@Valid @RequestBody TopicRequest request) {
        Topic topic = new Topic();
        apply(topic, request);
        topic.setCompleted(false);
        return repository.save(topic);
    }

    @PutMapping("/{id}")
    public Topic update(@PathVariable Long id, @Valid @RequestBody TopicRequest request) {
        Topic topic = getTopic(id);
        apply(topic, request);
        return repository.save(topic);
    }

    @PatchMapping("/{id}/completion")
    public Topic updateCompletion(@PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        Topic topic = getTopic(id);
        topic.setCompleted(Boolean.TRUE.equals(body.get("completed")));
        return repository.save(topic);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        repository.delete(getTopic(id));
    }

    private Topic getTopic(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tarefa não encontrada."));
    }

    private void apply(Topic topic, TopicRequest request) {
        topic.setTitle(request.title().trim());
        topic.setDescription(request.description() == null ? null : request.description().trim());
        topic.setSubject(request.subject() == null || request.subject().isBlank() ? "Geral" : request.subject().trim());
        topic.setDueDate(request.dueDate());
        topic.setPriority(request.priority() == null ? com.exemplo.studyflow.model.Priority.MEDIA : request.priority());
        topic.setEstimatedMinutes(request.estimatedMinutes() == null ? 30 : request.estimatedMinutes());
    }
}
