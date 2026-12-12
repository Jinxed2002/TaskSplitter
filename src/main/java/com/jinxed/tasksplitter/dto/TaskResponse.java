package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.analysis.ComplexityResult;
import com.jinxed.tasksplitter.analysis.FlagState;
import com.jinxed.tasksplitter.analysis.MismatchResult;
import com.jinxed.tasksplitter.entity.enums.Level;
import com.jinxed.tasksplitter.entity.enums.MilestoneMark;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A task with everything derived from it.
 *
 * @param displayedMinutes the children's total for a parent, the own estimate for a leaf
 * @param blocked          whether an unfinished dependency, its own or an ancestor's, holds it up
 * @param flagState        the state to show: a dismissed Split me flag reads as OK
 * @param complexity       the analysis, also when dismissed; null for parents and completed tasks
 * @param mismatch         null for leaves and completed tasks
 * @param mismatchFlagged  whether to show the Estimate mismatch flag (raised and not dismissed)
 */
public record TaskResponse(
        Long id,
        Long parentId,
        String title,
        int timeEstimateMinutes,
        long displayedMinutes,
        TaskStatus status,
        Integer uncertainty,
        Integer effort,
        List<String> requirements,
        String doneCondition,
        Level urgency,
        LocalDate dueDate,
        Level importance,
        ContextResponse context,
        List<Long> dependencyIds,
        int position,
        boolean leaf,
        long leafCount,
        long doneLeafCount,
        long descendantCount,
        boolean blocked,
        FlagState flagState,
        ComplexityResult complexity,
        boolean splitFlagDismissed,
        MismatchResult mismatch,
        boolean mismatchFlagged,
        boolean mismatchFlagDismissed,
        MilestoneMark milestoneMark,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt,
        Long version) {
}
