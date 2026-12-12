package com.jinxed.tasksplitter.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record CompletedView(List<MilestoneCard> milestones, List<Group> groups) {

    /** @param startDate first day of the month, or the Monday of the week */
    public record Group(LocalDate startDate, List<TaskResponse> tasks) {
    }

    /**
     * @param subtaskCount     all tasks below the milestone, at any depth
     * @param daysToCompletion days from creation to completion
     * @param subtasks         direct subtasks
     */
    public record MilestoneCard(Long taskId,
                                String title,
                                Instant completedAt,
                                long subtaskCount,
                                long totalMinutes,
                                long daysToCompletion,
                                List<TaskResponse> subtasks) {
    }
}
