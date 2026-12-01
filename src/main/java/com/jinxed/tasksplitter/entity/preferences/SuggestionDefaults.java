package com.jinxed.tasksplitter.entity.preferences;

import com.jinxed.tasksplitter.entity.enums.SuggestionOrdering;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Defaults for the Suggested ("What should I do now?") view.
 * The context list itself is the {@code task_context} table.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class SuggestionDefaults {

    @NotNull
    @Min(1)
    @Max(1_440)
    @Builder.Default
    @Column(name = "default_available_minutes", nullable = false)
    private Integer defaultAvailableMinutes = 30;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(name = "suggestion_ordering", nullable = false, length = 20)
    private SuggestionOrdering ordering = SuggestionOrdering.DUE_DATE_FIRST;
}
