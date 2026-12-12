package com.jinxed.tasksplitter.dto;

import java.util.List;

/**
 * @param suggestions    actionable tasks, best first
 * @param needsSplitting tasks flagged Split me, kept visible but not offered
 */
public record SuggestionResponse(int availableMinutes, List<Suggestion> suggestions, List<Suggestion> needsSplitting) {

    /** @param reason why the task appears, as one plain sentence */
    public record Suggestion(TaskResponse task, String reason) {
    }
}
