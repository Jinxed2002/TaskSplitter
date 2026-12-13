package com.jinxed.tasksplitter.controller;

import com.jinxed.tasksplitter.dto.CompletedView;
import com.jinxed.tasksplitter.dto.SuggestionRequest;
import com.jinxed.tasksplitter.dto.SuggestionResponse;
import com.jinxed.tasksplitter.dto.TaskFilter;
import com.jinxed.tasksplitter.dto.TaskGraph;
import com.jinxed.tasksplitter.dto.TaskNode;
import com.jinxed.tasksplitter.dto.TaskResponse;
import com.jinxed.tasksplitter.service.CompletedService;
import com.jinxed.tasksplitter.service.SuggestionService;
import com.jinxed.tasksplitter.service.TaskViewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The read-only views (scope sections 3.3, 3.4 and 3.6). Filters and suggestion inputs are query
 * parameters, all optional.
 */
@RestController
@RequestMapping("/views")
@RequiredArgsConstructor
public class ViewController {

    private final TaskViewService taskViewService;
    private final SuggestionService suggestionService;
    private final CompletedService completedService;

    @GetMapping("/tree")
    public List<TaskNode> tree(TaskFilter filter) {
        return taskViewService.tree(filter);
    }

    @GetMapping("/graph")
    public TaskGraph graph(TaskFilter filter) {
        return taskViewService.graph(filter);
    }

    @GetMapping("/matrix")
    public List<TaskResponse> matrix(TaskFilter filter) {
        return taskViewService.matrix(filter);
    }

    @GetMapping("/suggested")
    public SuggestionResponse suggested(@Valid SuggestionRequest request) {
        return suggestionService.suggest(request);
    }

    @GetMapping("/completed")
    public CompletedView completed(@RequestParam(required = false) String search,
                                   @RequestParam(required = false) Long contextId) {
        return completedService.view(search, contextId);
    }
}
