package com.jinxed.tasksplitter.exception;

/** The action loses data, so it must be repeated with an explicit confirmation. */
public class ConfirmationRequiredException extends BusinessRuleException {

    public ConfirmationRequiredException(String message) {
        super(message);
    }
}
