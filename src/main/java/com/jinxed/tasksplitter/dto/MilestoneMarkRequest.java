package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.entity.enums.MilestoneMark;
import jakarta.validation.constraints.NotNull;

public record MilestoneMarkRequest(@NotNull MilestoneMark milestoneMark) {
}
