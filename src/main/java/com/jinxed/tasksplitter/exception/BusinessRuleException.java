package com.jinxed.tasksplitter.exception;

/** The request is well formed but breaks a rule of the app. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
