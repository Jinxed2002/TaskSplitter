package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.analysis.ComplexityAnalyzer;
import com.jinxed.tasksplitter.analysis.ComplexityInput;
import com.jinxed.tasksplitter.analysis.ComplexityResult;
import com.jinxed.tasksplitter.analysis.FlagState;
import com.jinxed.tasksplitter.analysis.MismatchResult;
import com.jinxed.tasksplitter.dto.ContextResponse;
import com.jinxed.tasksplitter.dto.TaskResponse;
import com.jinxed.tasksplitter.entity.Task;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import com.jinxed.tasksplitter.entity.preferences.UserPreferences;
import com.jinxed.tasksplitter.repository.TaskRepository;
import com.jinxed.tasksplitter.repository.TaskRollup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Turns tasks into responses, deriving scores, flags and rollups on the way.
 * Must be called inside a transaction, because it follows lazy associations.
 */
@Component
@RequiredArgsConstructor
class TaskAssembler {

    private final TaskRepository taskRepository;
    private final PreferencesService preferencesService;

    TaskResponse toResponse(Task task) {
        return toResponses(List.of(task)).getFirst();
    }

    /** Keeps the order of the given tasks. */
    List<TaskResponse> toResponses(Collection<Task> tasks) {
        if (tasks.isEmpty()) {
            return List.of();
        }
        // A native query flushes pending changes first, so the totals and versions below are current.
        Map<Long, TaskRollup> rollups = taskRepository.findRollups(tasks
                        .stream()
                        .map(Task::getId)
                        .toList())
                .stream()
                .collect(Collectors.toMap(TaskRollup::getRootId, Function.identity()));
        UserPreferences preferences = preferencesService.current();
        return tasks
                .stream()
                .map(task -> toResponse(task, rollups.get(task.getId()), preferences))
                .toList();
    }

    private TaskResponse toResponse(Task task, TaskRollup rollup, UserPreferences preferences) {
        boolean leaf = rollup.getDescendantCount() == 0;
        boolean done = task.getStatus() == TaskStatus.DONE;

        ComplexityResult complexity = leaf && !done
                ? ComplexityAnalyzer.analyze(input(task), preferences.getScoring(), preferences.getLimits())
                : null;
        MismatchResult mismatch = !leaf && !done
                ? ComplexityAnalyzer.compareEstimate(task.getTimeEstimateMinutes(), rollup.getTotalMinutes(),
                        preferences.getMismatch())
                : null;

        return new TaskResponse(
                task.getId(),
                task.getParent() == null ? null : task.getParent().getId(),
                task.getTitle(),
                task.getTimeEstimateMinutes(),
                rollup.getTotalMinutes(),
                task.getStatus(),
                task.getUncertainty(),
                task.getEffort(),
                List.copyOf(task.getRequirements()),
                task.getDoneCondition(),
                task.getUrgency(),
                task.getDueDate(),
                task.getImportance(),
                ContextResponse.from(task.getContext()),
                task.getDependencies().
                        stream()
                        .map(Task::getId)
                        .sorted()
                        .toList(),
                task.getPosition(),
                leaf,
                rollup.getLeafCount(),
                rollup.getDoneLeafCount(),
                rollup.getDescendantCount(),
                !done && isBlocked(task),
                shownState(complexity, task.isSplitFlagDismissed()),
                complexity,
                task.isSplitFlagDismissed(),
                mismatch,
                mismatch != null && mismatch.flagged() && !task.isMismatchFlagDismissed(),
                task.isMismatchFlagDismissed(),
                task.getMilestoneMark(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getCompletedAt(),
                task.getVersion());
    }

    private static ComplexityInput input(Task task) {
        return new ComplexityInput(task.getTimeEstimateMinutes(), task.requirementCount(), task.getUncertainty(), task.getEffort());
    }

    private static FlagState shownState(ComplexityResult complexity, boolean dismissed) {
        if (complexity == null || (complexity.state() == FlagState.SPLIT_ME && dismissed)) {
            return FlagState.OK;
        }
        return complexity.state();
    }

    /** Blocked while any of its own dependencies, or any ancestor's, are unfinished. */
    private static boolean isBlocked(Task task) {
        for (Task current = task; current != null; current = current.getParent()) {
            if (current.getDependencies().stream().anyMatch(d -> d.getStatus() != TaskStatus.DONE)) {
                return true;
            }
        }
        return false;
    }
}
