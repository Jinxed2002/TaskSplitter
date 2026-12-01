package com.jinxed.tasksplitter.entity.preferences;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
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
 * Limits a leaf task is checked against (scope section 3.5, "Complexity limits").
 * Each factor can be switched off, in which case it is skipped by the flag rule.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class ComplexityLimits {

    /** Max effective time (time estimate inflated by uncertainty), in minutes. */
    @NotNull
    @Min(1)
    @Max(10_080)
    @Builder.Default
    @Column(name = "max_effective_minutes", nullable = false)
    private Integer maxEffectiveMinutes = 45;

    @NotNull
    @Min(0)
    @Max(50)
    @Builder.Default
    @Column(name = "max_requirements", nullable = false)
    private Integer maxRequirements = 3;

    @NotNull
    @Min(1)
    @Max(3)
    @Builder.Default
    @Column(name = "max_uncertainty", nullable = false)
    private Integer maxUncertainty = 2;

    @NotNull
    @Min(1)
    @Max(3)
    @Builder.Default
    @Column(name = "max_effort", nullable = false)
    private Integer maxEffort = 2;

    /** Max composite complexity score C. */
    @NotNull
    @DecimalMin("1.0")
    @DecimalMax("3.0")
    @Builder.Default
    @Column(name = "max_complexity", nullable = false)
    private Double maxComplexity = 2.0;

    /** C within this margin of the max counts as "Near limit". */
    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("2.0")
    @Builder.Default
    @Column(name = "near_limit_margin", nullable = false)
    private Double nearLimitMargin = 0.2;

    // Per-factor on/off switches

    @Builder.Default
    @Column(name = "time_limit_enabled", nullable = false)
    private boolean timeLimitEnabled = true;

    @Builder.Default
    @Column(name = "requirements_limit_enabled", nullable = false)
    private boolean requirementsLimitEnabled = true;

    @Builder.Default
    @Column(name = "uncertainty_limit_enabled", nullable = false)
    private boolean uncertaintyLimitEnabled = true;

    @Builder.Default
    @Column(name = "effort_limit_enabled", nullable = false)
    private boolean effortLimitEnabled = true;

    @Builder.Default
    @Column(name = "complexity_limit_enabled", nullable = false)
    private boolean complexityLimitEnabled = true;
}
