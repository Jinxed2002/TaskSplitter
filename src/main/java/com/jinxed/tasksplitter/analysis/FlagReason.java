package com.jinxed.tasksplitter.analysis;

/** One factor that triggered a flag, with the value, the limit and a plain sentence. */
public record FlagReason(Factor factor, double value, double limit, String message) {
}
