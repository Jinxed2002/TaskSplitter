package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.entity.enums.Level;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** @param availableMinutes null uses the default from the preferences */
public record SuggestionRequest(@Min(1) @Max(1_440) Integer availableMinutes, Long contextId, Level energy) {
}
