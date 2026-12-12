package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.entity.enums.Level;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Bulk entry: one line per subtask, all created at once. */
public record SplitRequest(@NotEmpty @Size(max = 100) List<@Valid @NotNull Line> lines) {

    /** Blank attributes are inherited. */
    public record Line(
            @NotBlank @Size(max = 255) String title,
            @NotNull @Min(1) @Max(10_080) Integer timeEstimateMinutes,
            Level urgency,
            Level importance,
            Long contextId) {

        public static Line of(String title, int timeEstimateMinutes) {
            return new Line(title, timeEstimateMinutes, null, null, null);
        }
    }
}
