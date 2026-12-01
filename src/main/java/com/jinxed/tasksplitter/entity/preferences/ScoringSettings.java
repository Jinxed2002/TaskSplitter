package com.jinxed.tasksplitter.entity.preferences;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.AssertTrue;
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
 * Scoring bands, weights and the uncertainty inflation factor used to compute
 * the composite complexity score (scope section 3.1).
 * <p>
 * Bands: a value up to {@code band1Max} scores 1, up to {@code band2Max} scores 2, above scores 3.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class ScoringSettings {

    // Time bands (effective minutes)

    @NotNull
    @Min(1)
    @Builder.Default
    @Column(name = "time_band1_max", nullable = false)
    private Integer timeBand1Max = 15;

    @NotNull
    @Min(2)
    @Builder.Default
    @Column(name = "time_band2_max", nullable = false)
    private Integer timeBand2Max = 60;

    // Requirement bands (requirements + dependencies)

    @NotNull
    @Min(0)
    @Builder.Default
    @Column(name = "requirements_band1_max", nullable = false)
    private Integer requirementsBand1Max = 1;

    @NotNull
    @Min(1)
    @Builder.Default
    @Column(name = "requirements_band2_max", nullable = false)
    private Integer requirementsBand2Max = 3;

    // Weights. They need not sum to 1: blank inputs drop out and the rest are rescaled.

    /** Time is always present, so its weight must be above zero. */
    @NotNull
    @DecimalMin(value = "0.0", inclusive = false)
    @DecimalMax("1.0")
    @Builder.Default
    @Column(name = "time_weight", nullable = false)
    private Double timeWeight = 0.35;

    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    @Builder.Default
    @Column(name = "requirements_weight", nullable = false)
    private Double requirementsWeight = 0.20;

    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    @Builder.Default
    @Column(name = "uncertainty_weight", nullable = false)
    private Double uncertaintyWeight = 0.25;

    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("1.0")
    @Builder.Default
    @Column(name = "effort_weight", nullable = false)
    private Double effortWeight = 0.20;

    /** k in T_eff = T * (1 + k * (U - 1)). Zero turns inflation off. */
    @NotNull
    @DecimalMin("0.0")
    @DecimalMax("2.0")
    @Builder.Default
    @Column(name = "uncertainty_inflation", nullable = false)
    private Double uncertaintyInflation = 0.25;

    @AssertTrue(message = "time bands must be increasing")
    private boolean isTimeBandsOrdered() {
        return timeBand1Max == null || timeBand2Max == null || timeBand1Max < timeBand2Max;
    }

    @AssertTrue(message = "requirement bands must be increasing")
    private boolean isRequirementBandsOrdered() {
        return requirementsBand1Max == null || requirementsBand2Max == null
                || requirementsBand1Max < requirementsBand2Max;
    }
}
