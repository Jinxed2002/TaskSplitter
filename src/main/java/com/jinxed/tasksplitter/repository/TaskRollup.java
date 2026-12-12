package com.jinxed.tasksplitter.repository;

/**
 * Totals for one task's subtree. For a leaf the totals describe the task itself.
 */
public interface TaskRollup {

    Long getRootId();

    /** Sum of the leaf estimates in the subtree. */
    Long getTotalMinutes();

    Long getLeafCount();

    Long getDoneLeafCount();

    /** Every task below the root, at any depth. Zero means the root is a leaf. */
    Long getDescendantCount();
}
