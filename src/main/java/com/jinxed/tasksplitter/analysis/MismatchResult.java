package com.jinxed.tasksplitter.analysis;

/**
 * Comparison of a parent's own estimate with the total of its pieces.
 *
 * @param percent signed discrepancy; positive when the pieces exceed the estimate
 */
public record MismatchResult(int estimateMinutes, long totalMinutes, long percent, boolean flagged, String message) {
}
