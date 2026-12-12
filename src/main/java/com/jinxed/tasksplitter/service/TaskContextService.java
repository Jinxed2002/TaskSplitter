package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.dto.ContextResponse;
import com.jinxed.tasksplitter.entity.TaskContext;
import com.jinxed.tasksplitter.entity.preferences.UserPreferences;
import com.jinxed.tasksplitter.exception.BusinessRuleException;
import com.jinxed.tasksplitter.exception.ResourceNotFoundException;
import com.jinxed.tasksplitter.repository.TaskContextRepository;
import com.jinxed.tasksplitter.repository.TaskRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The user's context list (scope section 3.5): add, rename, reorder, remove. */
@Service
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TaskContextService {

    private final TaskContextRepository contextRepository;
    private final TaskRepository taskRepository;
    private final PreferencesService preferencesService;

    public List<ContextResponse> list() {
        return contextRepository.findAllOrdered()
                .stream()
                .map(ContextResponse::from)
                .toList();
    }

    @Transactional
    public ContextResponse create(@NotBlank @Size(max = 50) String name) {
        String trimmed = name.strip();
        requireNameFree(trimmed, null);
        int position = contextRepository.findAllOrdered()
                .stream()
                .mapToInt(TaskContext::getPosition)
                .max()
                .orElse(-1) + 1;
        TaskContext context = TaskContext.builder().name(trimmed).position(position).build();
        return ContextResponse.from(contextRepository.saveAndFlush(context));
    }

    @Transactional
    public ContextResponse rename(Long id, @NotBlank @Size(max = 50) String name) {
        TaskContext context = require(id);
        String trimmed = name.strip();
        requireNameFree(trimmed, id);
        context.setName(trimmed);
        return ContextResponse.from(contextRepository.saveAndFlush(context));
    }

    /** @param orderedIds every context id, in the new order */
    @Transactional
    public List<ContextResponse> reorder(@NotNull List<@NotNull Long> orderedIds) {
        Map<Long, TaskContext> byId = contextRepository.findAll()
                .stream()
                .collect(Collectors.toMap(TaskContext::getId, Function.identity()));
        if (orderedIds.size() != byId.size() || !new HashSet<>(orderedIds).equals(byId.keySet())) {
            throw new BusinessRuleException("The new order must list every context exactly once");
        }
        for (int i = 0; i < orderedIds.size(); i++) {
            byId.get(orderedIds.get(i)).setPosition(i);
        }
        contextRepository.flush();
        return list();
    }

    /** Removes a context. Tasks and defaults that used it are left with no context. */
    @Transactional
    public void remove(Long id) {
        TaskContext context = require(id);
        taskRepository.findByContextId(id).forEach(task -> task.setContext(null));
        UserPreferences preferences = preferencesService.current();
        if (context.equals(preferences.getEntry().getDefaultContext())) {
            preferences.getEntry().setDefaultContext(null);
        }
        contextRepository.delete(context);
    }

    private TaskContext require(Long id) {
        return contextRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Context " + id + " does not exist"));
    }

    private void requireNameFree(String name, Long ownId) {
        contextRepository.findByNameIgnoreCase(name)
                .filter(existing -> !existing.getId().equals(ownId))
                .ifPresent(existing -> {
                    throw new BusinessRuleException("A context named \"" + existing.getName() + "\" already exists");
                });
    }
}
