package com.jinxed.tasksplitter.entity.enums;

/**
 * Status of a task. Users set it on leaves; for a parent the service keeps it in sync
 * with its children (done when all children are done), so it is never set by hand.
 */
public enum TaskStatus {
    NOT_STARTED,
    IN_PROGRESS,
    DONE
}
