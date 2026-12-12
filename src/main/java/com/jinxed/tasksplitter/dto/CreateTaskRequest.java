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
 * Only the title and estimate are required. A blank urgency, importance or context is filled from
 * the parent (when subtasks inherit) or from the entry defaults.
 */
public record CreateTaskRequest(
        Long parentId,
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

    public static CreateTaskRequest of(Long parentId, String title, int timeEstimateMinutes) {
        return new CreateTaskRequest(parentId, title, timeEstimateMinutes, null, null, null, null, null, null, null, null);
    }
}
