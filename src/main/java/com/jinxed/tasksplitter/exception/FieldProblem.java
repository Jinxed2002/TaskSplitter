package com.jinxed.tasksplitter.exception;

/** One invalid field of a request. */
public record FieldProblem(String field, String message) {
}
