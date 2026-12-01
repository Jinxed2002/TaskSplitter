package com.jinxed.tasksplitter.entity.preferences;

import com.jinxed.tasksplitter.entity.enums.ColorTheme;
import com.jinxed.tasksplitter.entity.enums.CompletedGrouping;
import com.jinxed.tasksplitter.entity.enums.ViewType;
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

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class DisplaySettings {

    @NotNull
    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(name = "default_view", nullable = false, length = 10)
    private ViewType defaultView = ViewType.TREE;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(name = "color_theme", nullable = false, length = 10)
    private ColorTheme colorTheme = ColorTheme.SYSTEM;

    /** Rolled-up estimate (minutes) at which a completed parent becomes a milestone. */
    @NotNull
    @Min(1)
    @Max(100_000)
    @Builder.Default
    @Column(name = "milestone_threshold_minutes", nullable = false)
    private Integer milestoneThresholdMinutes = 240;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(name = "completed_grouping", nullable = false, length = 10)
    private CompletedGrouping completedGrouping = CompletedGrouping.MONTH;
}
