package com.jinxed.tasksplitter.controller;

import com.jinxed.tasksplitter.dto.CreateTaskRequest;
import com.jinxed.tasksplitter.dto.DependenciesRequest;
import com.jinxed.tasksplitter.dto.MergeRequest;
import com.jinxed.tasksplitter.dto.MilestoneMarkRequest;
import com.jinxed.tasksplitter.dto.MoveTaskRequest;
import com.jinxed.tasksplitter.dto.SplitRequest;
import com.jinxed.tasksplitter.dto.SplitResponse;
import com.jinxed.tasksplitter.dto.StatusRequest;
import com.jinxed.tasksplitter.dto.TaskResponse;
import com.jinxed.tasksplitter.dto.UpdateTaskRequest;
import com.jinxed.tasksplitter.service.TaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

/** Everything that changes tasks (scope sections 3.1 and 3.2). */
@RestController
@RequestMapping("/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    // ---------------------------------------------------------------
    // Entry and editing
    // ---------------------------------------------------------------

    @PostMapping
    public ResponseEntity<TaskResponse> create(@Valid @RequestBody CreateTaskRequest request) {
        TaskResponse created = taskService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").build(created.id());
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    public TaskResponse get(@PathVariable Long id) {
        return taskService.get(id);
    }

    @PutMapping("/{id}")
    public TaskResponse update(@PathVariable Long id, @Valid @RequestBody UpdateTaskRequest request) {
        return taskService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean includeCompleted) {
        taskService.delete(id, includeCompleted);
    }

    /** Bulk entry: creates all the subtasks at once. */
    @PostMapping("/{id}/subtasks")
    @ResponseStatus(HttpStatus.CREATED)
    public SplitResponse split(@PathVariable Long id, @Valid @RequestBody SplitRequest request) {
        return taskService.split(id, request);
    }

    // ---------------------------------------------------------------
    // Status and milestones
    // ---------------------------------------------------------------

    @PutMapping("/{id}/status")
    public TaskResponse setStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return taskService.setStatus(id, request.status());
    }

    @PutMapping("/{id}/milestone-mark")
    public TaskResponse setMilestoneMark(@PathVariable Long id, @Valid @RequestBody MilestoneMarkRequest request) {
        return taskService.setMilestoneMark(id, request.milestoneMark());
    }

    // ---------------------------------------------------------------
    // Flags
    // ---------------------------------------------------------------

    @PostMapping("/{id}/dismiss-split-flag")
    public TaskResponse dismissSplitFlag(@PathVariable Long id) {
        return taskService.dismissSplitFlag(id);
    }

    @PostMapping("/{id}/dismiss-mismatch-flag")
    public TaskResponse dismissMismatchFlag(@PathVariable Long id) {
        return taskService.dismissMismatchFlag(id);
    }

    @PostMapping("/{id}/accept-children-total")
    public TaskResponse acceptChildrenTotal(@PathVariable Long id) {
        return taskService.acceptChildrenTotal(id);
    }

    // ---------------------------------------------------------------
    // Dependencies and reorganizing
    // ---------------------------------------------------------------

    @PutMapping("/{id}/dependencies")
    public TaskResponse setDependencies(@PathVariable Long id, @Valid @RequestBody DependenciesRequest request) {
        return taskService.setDependencies(id, request.dependencyIds());
    }

    @PostMapping("/{id}/move")
    public TaskResponse move(@PathVariable Long id, @Valid @RequestBody MoveTaskRequest request) {
        return taskService.move(id, request);
    }

    /** Merges this task into the target, which is returned. This task is deleted. */
    @PostMapping("/{id}/merge")
    public TaskResponse merge(@PathVariable Long id, @Valid @RequestBody MergeRequest request) {
        return taskService.merge(id, request.targetId());
    }
}
