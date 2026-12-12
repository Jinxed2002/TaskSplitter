package com.jinxed.tasksplitter.analysis;

import com.jinxed.tasksplitter.entity.preferences.ComplexityLimits;
import com.jinxed.tasksplitter.entity.preferences.EstimateMismatchSettings;
import com.jinxed.tasksplitter.entity.preferences.ScoringSettings;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The complexity formula, flag rule and mismatch rule (scope section 3.1).
 * Pure functions with no database access.
 */
public final class ComplexityAnalyzer {

    /** Absorbs floating-point noise, so a score of 1.7999999 still counts as 1.8. */
    private static final double EPSILON = 1e-9;

    private ComplexityAnalyzer() {
    }

    public static ComplexityResult analyze(ComplexityInput input, ScoringSettings scoring, ComplexityLimits limits) {
        double effectiveMinutes = effectiveMinutes(input, scoring);
        double score = score(input, effectiveMinutes, scoring);

        List<FlagReason> over = new ArrayList<>();
        List<FlagReason> near = new ArrayList<>();

        if (limits.isTimeLimitEnabled()) {
            check(Factor.TIME,
                    effectiveMinutes,
                    limits.getMaxEffectiveMinutes(),
                    0,
                    timeLabel(input, effectiveMinutes),
                    over,
                    near);
        }
        if (limits.isRequirementsLimitEnabled()) {
            check(Factor.REQUIREMENTS,
                    input.requirements(),
                    limits.getMaxRequirements(),
                    0,
                    input.requirements() + (input.requirements() == 1 ? " requirement" : " requirements"),
                    over,
                    near);
        }
        if (limits.isUncertaintyLimitEnabled() && input.uncertainty() != null) {
            check(Factor.UNCERTAINTY,
                    input.uncertainty(),
                    limits.getMaxUncertainty(),
                    0,
                    "uncertainty " + input.uncertainty(),
                    over,
                    near);
        }
        if (limits.isEffortLimitEnabled() && input.effort() != null) {
            check(Factor.EFFORT,
                    input.effort(),
                    limits.getMaxEffort(),
                    0,
                    "effort " + input.effort(),
                    over,
                    near);
        }
        if (limits.isComplexityLimitEnabled()) {
            check(Factor.COMPLEXITY,
                    score,
                    limits.getMaxComplexity(),
                    limits.getNearLimitMargin(),
                    "complexity " + number(score),
                    over,
                    near);
        }

        if (!over.isEmpty()) {
            return new ComplexityResult(effectiveMinutes, score, FlagState.SPLIT_ME, List.copyOf(over));
        }
        if (!near.isEmpty()) {
            return new ComplexityResult(effectiveMinutes, score, FlagState.NEAR_LIMIT, List.copyOf(near));
        }
        return new ComplexityResult(effectiveMinutes, score, FlagState.OK, List.of());
    }

    public static MismatchResult compareEstimate(int estimate, long total, EstimateMismatchSettings settings) {
        long gap = Math.abs(total - estimate);
        // Cross-multiplied to stay in whole numbers: gap / estimate > tolerance / 100
        boolean flagged = gap * 100 > (long) settings.getTolerancePercent() * estimate && gap >= settings.getMinGapMinutes();
        long percent = Math.round((total - estimate) * 100.0 / estimate);
        String message = "Pieces total %d min against an estimate of %d min (%s%d%%)".formatted(total, estimate, percent > 0 ? "+" : "", percent);
        return new MismatchResult(estimate, total, percent, flagged, message);
    }

    /** T_eff = T * (1 + k * (U - 1)); a blank uncertainty counts as 1. */
    private static double effectiveMinutes(ComplexityInput input, ScoringSettings scoring) {
        int uncertainty = input.uncertainty() == null ? 1 : input.uncertainty();
        return input.minutes() * (1 + scoring.getUncertaintyInflation() * (uncertainty - 1));
    }

    /** Weighted average over the inputs that are filled in. */
    private static double score(ComplexityInput input, double effectiveMinutes, ScoringSettings scoring) {
        double weights = scoring.getTimeWeight();
        double sum = weights * band(effectiveMinutes, scoring.getTimeBand1Max(), scoring.getTimeBand2Max());
        weights += scoring.getRequirementsWeight();
        sum += scoring.getRequirementsWeight() * band(input.requirements(), scoring.getRequirementsBand1Max(), scoring.getRequirementsBand2Max());
        if (input.uncertainty() != null) {
            weights += scoring.getUncertaintyWeight();
            sum += scoring.getUncertaintyWeight() * input.uncertainty();
        }
        if (input.effort() != null) {
            weights += scoring.getEffortWeight();
            sum += scoring.getEffortWeight() * input.effort();
        }
        return sum / weights;
    }

    private static int band(double value, int band1Max, int band2Max) {
        if (value <= band1Max + EPSILON) {
            return 1;
        }
        return value <= band2Max + EPSILON ? 2 : 3;
    }

    private static void check(Factor factor,
                              double value,
                              double limit,
                              double margin,
                              String label,
                              List<FlagReason> over,
                              List<FlagReason> near) {
        if (value > limit + EPSILON) {
            over.add(new FlagReason(factor, value, limit, "Over limit: %s, limit is %s".formatted(label, number(limit))));
        } else if (value >= limit - margin - EPSILON) {
            near.add(new FlagReason(factor, value, limit, "Near limit: %s, limit is %s".formatted(label, number(limit))));
        }
    }

    private static String timeLabel(ComplexityInput input, double effectiveMinutes) {
        if (Math.abs(effectiveMinutes - input.minutes()) < EPSILON) {
            return input.minutes() + " min estimate";
        }
        return "%d min estimate (%s min allowing for uncertainty)".formatted(input.minutes(), number(effectiveMinutes));
    }

    /** At most two decimals, without trailing zeros. */
    private static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value).replaceAll("\\.?0+$", "");
    }
}
