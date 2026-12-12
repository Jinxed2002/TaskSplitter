package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.entity.enums.TaskStatus;

/** Filters for the working views. A null field is not applied. */
public record TaskFilter(TaskStatus status, Long contextId, Flag flag) {

    public enum Flag {
        OK,
        NEAR_LIMIT,
        SPLIT_ME,
        ESTIMATE_MISMATCH
    }

    public static TaskFilter none() {
        return new TaskFilter(null, null, null);
    }
}
