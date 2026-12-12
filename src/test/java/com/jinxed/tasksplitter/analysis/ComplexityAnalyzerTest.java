package com.jinxed.tasksplitter.analysis;

import com.jinxed.tasksplitter.entity.preferences.ComplexityLimits;
import com.jinxed.tasksplitter.entity.preferences.EstimateMismatchSettings;
import com.jinxed.tasksplitter.entity.preferences.ScoringSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ComplexityAnalyzerTest {

    private final ScoringSettings scoring = new ScoringSettings();
    private final ComplexityLimits limits = new ComplexityLimits();

    private ComplexityResult analyze(int minutes, int requirements, Integer uncertainty, Integer effort) {
        return ComplexityAnalyzer.analyze(
                new ComplexityInput(minutes, requirements, uncertainty, effort), scoring, limits);
    }

    @ParameterizedTest
    @CsvSource({
            "10, 0, 1, 1, 10,    1.00, OK",
            "30, 2, 2, 1, 37.5,  1.80, NEAR_LIMIT",
            "90, 3, 2, 2, 112.5, 2.35, SPLIT_ME"})
    void workedExamplesFromTheScope(int minutes, int requirements, int uncertainty, int effort,
                                    double effective, double score, FlagState state) {
        ComplexityResult result = analyze(minutes, requirements, uncertainty, effort);
        assertThat(result.effectiveMinutes()).isCloseTo(effective, within(1e-9));
        assertThat(result.score()).isCloseTo(score, within(1e-9));
        assertThat(result.state()).isEqualTo(state);
    }

    @Test
    void blankInputsDropOutAndWeightsAreRescaled() {
        assertThat(analyze(10, 0, null, null).score()).isEqualTo(1.0);
        assertThat(analyze(10, 0, null, 3).score()).isCloseTo((0.35 + 0.2 + 0.6) / 0.75, within(1e-9));
    }

    @Test
    void timeAtTheLimitIsNearAndAboveItIsOver() {
        limits.setComplexityLimitEnabled(false);
        assertThat(analyze(44, 0, null, null).state()).isEqualTo(FlagState.OK);
        assertThat(analyze(45, 0, null, null).state()).isEqualTo(FlagState.NEAR_LIMIT);
        assertThat(analyze(46, 0, null, null).state()).isEqualTo(FlagState.SPLIT_ME);
    }

    @Test
    void oneExtremeFactorIsEnough() {
        ComplexityResult result = analyze(5, 0, 1, 3);
        assertThat(result.state()).isEqualTo(FlagState.SPLIT_ME);
        assertThat(result.reasons()).extracting(FlagReason::factor).containsExactly(Factor.EFFORT);
    }

    @Test
    void disabledFactorsAreSkipped() {
        limits.setEffortLimitEnabled(false);
        assertThat(analyze(5, 0, 1, 3).state()).isEqualTo(FlagState.OK);
    }

    @Test
    void explanationNamesValueAndLimit() {
        assertThat(analyze(90, 0, null, null).reasons().getFirst().message())
                .isEqualTo("Over limit: 90 min estimate, limit is 45");
    }

    @ParameterizedTest
    @CsvSource({"90, 140, true", "90, 112, false", "90, 113, true", "100, 125, false", "20, 29, false", "20, 30, true",
            "90, 50, true"})
    void mismatchNeedsBothTheToleranceAndTheMinimumGap(int estimate, long total, boolean flagged) {
        assertThat(ComplexityAnalyzer.compareEstimate(estimate, total, new EstimateMismatchSettings()).flagged())
                .isEqualTo(flagged);
    }

    @Test
    void mismatchMessageMatchesTheScope() {
        assertThat(ComplexityAnalyzer.compareEstimate(90, 140, new EstimateMismatchSettings()).message())
                .isEqualTo("Pieces total 140 min against an estimate of 90 min (+56%)");
    }
}
