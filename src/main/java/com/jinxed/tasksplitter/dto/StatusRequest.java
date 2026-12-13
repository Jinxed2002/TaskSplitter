package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import jakarta.validation.constraints.NotNull;

public record StatusRequest(@NotNull TaskStatus status) {
}
