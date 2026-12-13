package com.jinxed.tasksplitter.controller;

import com.jinxed.tasksplitter.dto.ContextOrderRequest;
import com.jinxed.tasksplitter.dto.ContextRequest;
import com.jinxed.tasksplitter.dto.ContextResponse;
import com.jinxed.tasksplitter.service.TaskContextService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The user's context list (scope section 3.5). */
@RestController
@RequestMapping("/contexts")
@RequiredArgsConstructor
public class ContextController {

    private final TaskContextService contextService;

    @GetMapping
    public List<ContextResponse> list() {
        return contextService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContextResponse create(@Valid @RequestBody ContextRequest request) {
        return contextService.create(request.name());
    }

    @PutMapping("/{id}")
    public ContextResponse rename(@PathVariable Long id, @Valid @RequestBody ContextRequest request) {
        return contextService.rename(id, request.name());
    }

    @PutMapping("/order")
    public List<ContextResponse> reorder(@Valid @RequestBody ContextOrderRequest request) {
        return contextService.reorder(request.contextIds());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long id) {
        contextService.remove(id);
    }
}
