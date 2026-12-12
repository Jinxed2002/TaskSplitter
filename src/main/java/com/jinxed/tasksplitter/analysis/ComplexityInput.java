package com.jinxed.tasksplitter.analysis;

/**
 * What the analysis needs to know about a task. A null uncertainty or effort was left blank.
 *
 * @param requirements requirements plus dependencies; none listed counts as zero, not as blank
 */
public record ComplexityInput(int minutes, int requirements, Integer uncertainty, Integer effort) {
}
