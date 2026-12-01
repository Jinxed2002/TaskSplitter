package com.jinxed.tasksplitter.entity.preferences;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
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
 * When a parent's children total differs from its own estimate enough to raise
 * the Estimate mismatch flag: both the relative gap and the absolute gap must be exceeded.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class EstimateMismatchSettings {

    @NotNull
    @Min(0)
    @Max(500)
    @Builder.Default
    @Column(name = "mismatch_tolerance_percent", nullable = false)
    private Integer tolerancePercent = 25;

    @NotNull
    @Min(0)
    @Max(1_440)
    @Builder.Default
    @Column(name = "mismatch_min_gap_minutes", nullable = false)
    private Integer minGapMinutes = 10;
}
