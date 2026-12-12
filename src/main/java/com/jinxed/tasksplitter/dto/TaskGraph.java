package com.jinxed.tasksplitter.dto;

import java.util.List;

/** Tasks plus the two kinds of link between them. */
public record TaskGraph(List<TaskResponse> nodes, List<Edge> edges) {

    /**
     * For {@code HIERARCHY}, {@code from} is the parent and {@code to} the child.
     * For {@code DEPENDENCY}, {@code from} must finish before {@code to}.
     */
    public record Edge(Long from, Long to, EdgeType type) {
    }

    public enum EdgeType {
        HIERARCHY,
        DEPENDENCY
    }
}
