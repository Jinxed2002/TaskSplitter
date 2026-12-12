package com.jinxed.tasksplitter.analysis;

import java.util.List;

public record ComplexityResult(double effectiveMinutes, double score, FlagState state, List<FlagReason> reasons) {
}
