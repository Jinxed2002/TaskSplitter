package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.entity.Task;
import com.jinxed.tasksplitter.entity.enums.Level;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * Replaces all editable fields, so a null clears the field. Status, parent and dependencies have
 * their own operations.
 *
 * @param version the version the caller read; null skips the stale-data check
 */
public record UpdateTaskRequest(
        Long version,
        @NotBlank @Size(max = 255) String title,
        @NotNull @Min(1) @Max(10_080) Integer timeEstimateMinutes,
        @Min(Task.MIN_SCALE) @Max(Task.MAX_SCALE) Integer uncertainty,
        @Min(Task.MIN_SCALE) @Max(Task.MAX_SCALE) Integer effort,
        @Size(max = 20) List<@NotBlank @Size(max = 255) String> requirements,
        @Size(max = 1000) String doneCondition,
        Level urgency,
        LocalDate dueDate,
        Level importance,
        Long contextId) {
}
