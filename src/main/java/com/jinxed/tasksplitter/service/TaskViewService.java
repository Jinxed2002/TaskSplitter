package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.analysis.FlagState;
import com.jinxed.tasksplitter.dto.TaskFilter;
import com.jinxed.tasksplitter.dto.TaskGraph;
import com.jinxed.tasksplitter.dto.TaskNode;
import com.jinxed.tasksplitter.dto.TaskResponse;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import com.jinxed.tasksplitter.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The three working views (scope section 3.3). Completed tasks never appear here. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TaskViewService {

    private final TaskRepository taskRepository;
    private final TaskAssembler assembler;

    /** Matching tasks, plus the ancestors needed to place them in the outline. */
    public List<TaskNode> tree(TaskFilter filter) {
        List<TaskResponse> active = active();
        Map<Long, TaskResponse> byId = new HashMap<>();
        active.forEach(task -> byId.put(task.id(), task));

        Set<Long> visible = new HashSet<>();
        for (TaskResponse task : active) {
            if (matches(task, filter)) {
                for (TaskResponse t = task; t != null && visible.add(t.id()); ) {
                    t = t.parentId() == null ? null : byId.get(t.parentId());
                }
            }
        }

        Map<Long, List<TaskResponse>> byParent = new HashMap<>();
        for (TaskResponse task : active) {
            if (visible.contains(task.id())) {
                byParent.computeIfAbsent(task.parentId(), key -> new ArrayList<>()).add(task);
            }
        }
        return nodes(null, byParent);
    }

    /** Matching tasks and the links between them. */
    public TaskGraph graph(TaskFilter filter) {
        List<TaskResponse> nodes = active()
                .stream()
                .filter(task -> matches(task, filter))
                .toList();
        Set<Long> ids = nodes.stream()
                .map(TaskResponse::id)
                .collect(Collectors.toSet());
        List<TaskGraph.Edge> edges = new ArrayList<>();
        for (TaskResponse task : nodes) {
            if (task.parentId() != null && ids.contains(task.parentId())) {
                edges.add(new TaskGraph.Edge(task.parentId(), task.id(), TaskGraph.EdgeType.HIERARCHY));
            }
            task.dependencyIds().stream().filter(ids::contains).forEach(dependencyId ->
                    edges.add(new TaskGraph.Edge(dependencyId, task.id(), TaskGraph.EdgeType.DEPENDENCY)));
        }
        return new TaskGraph(nodes, edges);
    }

    /** Matching leaf tasks. Each carries its urgency and importance, which place it on the grid. */
    public List<TaskResponse> matrix(TaskFilter filter) {
        return active()
                .stream()
                .filter(TaskResponse::leaf)
                .filter(task -> matches(task, filter))
                .toList();
    }

    private List<TaskResponse> active() {
        return assembler.toResponses(taskRepository.findAllOrdered()
                .stream()
                .filter(task -> task.getStatus() != TaskStatus.DONE)
                .toList());
    }

    private static List<TaskNode> nodes(Long parentId, Map<Long, List<TaskResponse>> byParent) {
        return byParent.getOrDefault(parentId, List.of())
                .stream()
                .map(task -> new TaskNode(task, nodes(task.id(), byParent)))
                .toList();
    }

    private static boolean matches(TaskResponse task, TaskFilter filter) {
        if (filter.status() != null && task.status() != filter.status()) {
            return false;
        }
        if (filter.contextId() != null
                && (task.context() == null || !filter.contextId().equals(task.context().id()))) {
            return false;
        }
        if (filter.flag() == null) {
            return true;
        }
        return switch (filter.flag()) {
            case OK -> task.flagState() == FlagState.OK && !task.mismatchFlagged();
            case NEAR_LIMIT -> task.flagState() == FlagState.NEAR_LIMIT;
            case SPLIT_ME -> task.flagState() == FlagState.SPLIT_ME;
            case ESTIMATE_MISMATCH -> task.mismatchFlagged();
        };
    }
}
