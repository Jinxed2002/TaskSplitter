package com.jinxed.tasksplitter.exception;

/** The requested record does not exist. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
