package com.jinxed.tasksplitter.exception;

/** Tells clients what kind of problem occurred, without having to parse the message. */
public enum ErrorCode {
    /** One or more fields are invalid; the response lists them. */
    VALIDATION_FAILED,
    /** The request could not be understood, for example broken JSON or an unknown enum value. */
    BAD_REQUEST,
    NOT_FOUND,
    BUSINESS_RULE,
    /** Repeat the request with its confirmation parameter to go ahead. */
    CONFIRMATION_REQUIRED,
    /** Reload the record and try again. */
    STALE_DATA,
    /** The change clashes with data that is already stored. */
    CONFLICT,
    /** Any other problem with how the request was made, such as an unsupported method. */
    REQUEST_NOT_SUPPORTED,
    INTERNAL_ERROR
}
