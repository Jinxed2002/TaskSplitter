package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.entity.enums.Level;
import com.jinxed.tasksplitter.entity.preferences.ComplexityLimits;
import com.jinxed.tasksplitter.entity.preferences.DisplaySettings;
import com.jinxed.tasksplitter.entity.preferences.EntryDefaults;
import com.jinxed.tasksplitter.entity.preferences.EstimateMismatchSettings;
import com.jinxed.tasksplitter.entity.preferences.ScoringSettings;
import com.jinxed.tasksplitter.entity.preferences.SuggestionDefaults;
import com.jinxed.tasksplitter.entity.preferences.UserPreferences;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * All settings, for reading and for replacing them as a whole.
 *
 * @param version null skips the stale-data check on update
 */
public record PreferencesDto(
        Long version,
        @Valid @NotNull ComplexityLimits limits,
        @Valid @NotNull ScoringSettings scoring,
        @Valid @NotNull EstimateMismatchSettings mismatch,
        @Valid @NotNull Entry entry,
        @Valid @NotNull SuggestionDefaults suggestions,
        @Valid @NotNull DisplaySettings display,
        @NotEmpty @Size(max = 12) List<@NotNull @Min(1) @Max(1_440) Integer> quickPickMinutes) {

    /** {@link EntryDefaults} with the context as an id. */
    public record Entry(Level defaultUrgency,
                        Level defaultImportance,
                        Long defaultContextId,
                        boolean subtasksInheritAttributes) {
    }

    public static PreferencesDto from(UserPreferences preferences) {
        EntryDefaults entry = preferences.getEntry();
        Long contextId = entry.getDefaultContext() == null ? null : entry.getDefaultContext().getId();
        return new PreferencesDto(
                preferences.getVersion(),
                preferences.getLimits(),
                preferences.getScoring(),
                preferences.getMismatch(),
                new Entry(entry.getDefaultUrgency(),
                        entry.getDefaultImportance(),
                        contextId,
                        entry.isSubtasksInheritAttributes()),
                preferences.getSuggestions(),
                preferences.getDisplay(),
                List.copyOf(preferences.getQuickPickMinutes()));
    }
}
