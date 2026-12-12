package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.entity.Task;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import com.jinxed.tasksplitter.exception.BusinessRuleException;
import com.jinxed.tasksplitter.exception.ResourceNotFoundException;
import com.jinxed.tasksplitter.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/** Rules that span several rows of the tree, shared by the services. */
@Component
@RequiredArgsConstructor
class TaskHierarchy {

    private static final Comparator<Task> DISPLAY_ORDER = Comparator.comparing(Task::getPosition)
            .thenComparing(Task::getId, Comparator.nullsLast(Comparator.naturalOrder()));

    private final TaskRepository taskRepository;
    private final Clock clock;

    Task require(Long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task " + id + " does not exist"));
    }

    /** The children of a parent, or the top-level tasks when it is null, in display order. */
    List<Task> childrenOf(Task parent) {
        List<Task> children = new ArrayList<>(parent == null ? taskRepository.findRoots() : parent.getChildren());
        children.sort(DISPLAY_ORDER);
        return children;
    }

    int nextPosition(Task parent) {
        return childrenOf(parent)
                .stream()
                .mapToInt(Task::getPosition)
                .max()
                .orElse(-1) + 1;
    }

    /** Sets a status together with the completion date, which must always agree. */
    void applyStatus(Task task, TaskStatus status) {
        if (status == task.getStatus()) {
            return;
        }
        task.setStatus(status);
        // Microseconds are what Postgres keeps, so the value reads back unchanged.
        task.setCompletedAt(status == TaskStatus.DONE ? Instant.now(clock).truncatedTo(ChronoUnit.MICROS) : null);
    }

    /** Re-derives the status of a parent and everything above it from their children. */
    void refreshStatusFrom(Task parent) {
        for (Task current = parent; current != null; current = current.getParent()) {
            deriveStatus(current);
        }
    }

    private void deriveStatus(Task parent) {
        List<Task> children = parent.getChildren();
        if (children.isEmpty()) {
            return;
        }
        if (children
                .stream()
                .allMatch(c -> c.getStatus() == TaskStatus.DONE)) {
            parent.setStatus(TaskStatus.DONE);
            parent.setCompletedAt(children
                    .stream()
                    .map(Task::getCompletedAt)
                    .max(Comparator.naturalOrder())
                    .orElseThrow());
            return;
        }
        boolean started = children
                .stream()
                .anyMatch(c -> c.getStatus() != TaskStatus.NOT_STARTED);
        parent.setStatus(started ? TaskStatus.IN_PROGRESS : TaskStatus.NOT_STARTED);
        parent.setCompletedAt(null);
    }

    /** A dismissed mismatch flag returns once the total of the pieces may have changed. */
    void clearMismatchDismissalFrom(Task parent) {
        for (Task current = parent; current != null; current = current.getParent()) {
            current.setMismatchFlagDismissed(false);
        }
    }

    /** New work cannot go under a completed leaf, because that would silently undo its completion. */
    void requireCanTakeChildren(Task parent) {
        if (parent != null && parent.isLeaf() && parent.getStatus() == TaskStatus.DONE) {
            throw new BusinessRuleException("\"" + parent.getTitle() + "\" is completed. Reopen it before adding subtasks.");
        }
    }

    /** Whether the two tasks share a parent. Top-level tasks have no parent, so they are not siblings. */
    static boolean areSiblings(Task a, Task b) {
        return a.getParent() != null && a.getParent().equals(b.getParent());
    }

    static void requireNoDependencyCycle(Collection<Task> tasks) {
        if (hasCycle(tasks, Task::getDependencies)) {
            throw new BusinessRuleException("These dependencies would form a circle");
        }
    }

    /** Depth-first search with an explicit path, so it works for any graph of records. */
    static <T> boolean hasCycle(Collection<T> nodes, Function<T, ? extends Collection<T>> next) {
        Set<T> finished = new HashSet<>();
        for (T node : nodes) {
            if (reachesPath(node, next, new HashSet<>(), finished)) {
                return true;
            }
        }
        return false;
    }

    private static <T> boolean reachesPath(T node, Function<T, ? extends Collection<T>> next, Set<T> path, Set<T> finished) {
        if (finished.contains(node)) {
            return false;
        }
        if (!path.add(node)) {
            return true;
        }
        for (T target : next.apply(node)) {
            if (Objects.nonNull(target) && reachesPath(target, next, path, finished)) {
                return true;
            }
        }
        path.remove(node);
        finished.add(node);
        return false;
    }
}
