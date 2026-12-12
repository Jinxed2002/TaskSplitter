package com.jinxed.tasksplitter.dto;

import java.util.List;

/**
 * @param parent           the split task, re-evaluated
 * @param subtasks         the new subtasks, each already analyzed
 * @param remainingMinutes the parent's estimate minus the total of all its pieces; negative when over budget
 */
public record SplitResponse(TaskResponse parent, List<TaskResponse> subtasks, long remainingMinutes) {
}
