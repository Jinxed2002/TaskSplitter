package com.jinxed.tasksplitter.dto;

import jakarta.validation.constraints.Min;

/**
 * @param newParentId              null promotes the task to the top level
 * @param position                 index among the new siblings; null appends
 * @param confirmClearDependencies must be true to change the parent of a task that has dependency links;
 *                                 null counts as false
 */
public record MoveTaskRequest(Long newParentId, @Min(0) Integer position, Boolean confirmClearDependencies) {

    public MoveTaskRequest {
        confirmClearDependencies = Boolean.TRUE.equals(confirmClearDependencies);
    }
}
