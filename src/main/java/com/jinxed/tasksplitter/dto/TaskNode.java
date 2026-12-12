package com.jinxed.tasksplitter.dto;

import java.util.List;

/** A task with its children, for the tree view. */
public record TaskNode(TaskResponse task, List<TaskNode> children) {
}
