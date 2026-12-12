package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.entity.Task;
import com.jinxed.tasksplitter.entity.enums.Level;
import com.jinxed.tasksplitter.entity.enums.MilestoneMark;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * The whole database as plain data. Ids only link records inside the file; an import assigns new ones.
 */
public record DataExport(
        int formatVersion,
        Instant exportedAt,
        @Valid @NotNull PreferencesDto preferences,
        @NotNull List<@Valid @NotNull ContextData> contexts,
        @NotNull List<@Valid @NotNull TaskData> tasks) {

    public static final int FORMAT_VERSION = 1;

    public record ContextData(@NotNull Long id, @NotBlank @Size(max = 50) String name, @Min(0) int position) {
    }

    public record TaskData(
            @NotNull Long id,
            Long parentId,
            @NotBlank @Size(max = 255) String title,
            @NotNull @Min(1) @Max(10_080) Integer timeEstimateMinutes,
            @NotNull TaskStatus status,
            @Min(Task.MIN_SCALE) @Max(Task.MAX_SCALE) Integer uncertainty,
            @Min(Task.MIN_SCALE) @Max(Task.MAX_SCALE) Integer effort,
            @NotNull @Size(max = 20) List<@NotBlank @Size(max = 255) String> requirements,
            @Size(max = 1000) String doneCondition,
            Level urgency,
            LocalDate dueDate,
            Level importance,
            Long contextId,
            @Min(0) int position,
            @NotNull List<@NotNull Long> dependencyIds,
            @NotNull Instant createdAt,
            Instant completedAt,
            @NotNull MilestoneMark milestoneMark,
            boolean splitFlagDismissed,
            boolean mismatchFlagDismissed) {
    }
}
