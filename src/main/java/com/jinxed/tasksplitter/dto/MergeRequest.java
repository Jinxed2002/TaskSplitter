package com.jinxed.tasksplitter.dto;

import jakarta.validation.constraints.NotNull;

/** @param targetId the task that is kept */
public record MergeRequest(@NotNull Long targetId) {
}
