package com.jinxed.tasksplitter.exception;

/** The record changed since the caller last read it. */
public class StaleDataException extends RuntimeException {

    public StaleDataException(String message) {
        super(message);
    }
}
