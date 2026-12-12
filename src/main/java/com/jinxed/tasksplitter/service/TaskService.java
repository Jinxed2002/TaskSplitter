package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.dto.CreateTaskRequest;
import com.jinxed.tasksplitter.dto.MoveTaskRequest;
import com.jinxed.tasksplitter.dto.SplitRequest;
import com.jinxed.tasksplitter.dto.SplitResponse;
import com.jinxed.tasksplitter.dto.TaskResponse;
import com.jinxed.tasksplitter.dto.UpdateTaskRequest;
import com.jinxed.tasksplitter.entity.Task;
import com.jinxed.tasksplitter.entity.TaskContext;
import com.jinxed.tasksplitter.entity.enums.MilestoneMark;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import com.jinxed.tasksplitter.entity.preferences.EntryDefaults;
import com.jinxed.tasksplitter.exception.BusinessRuleException;
import com.jinxed.tasksplitter.exception.ConfirmationRequiredException;
import com.jinxed.tasksplitter.exception.ResourceNotFoundException;
import com.jinxed.tasksplitter.exception.StaleDataException;
import com.jinxed.tasksplitter.analysis.FlagState;
import com.jinxed.tasksplitter.repository.TaskContextRepository;
import com.jinxed.tasksplitter.repository.TaskRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Everything that changes tasks: entry, editing, status, flags, dependencies and reorganizing
 * (scope sections 3.1 and 3.2).
 */
@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class TaskService {

    static final int MAX_ESTIMATE_MINUTES = 10_080;
    private static final int MAX_REQUIREMENTS = 20;

    private final TaskRepository taskRepository;
    private final TaskContextRepository contextRepository;
    private final PreferencesService preferencesService;
    private final TaskHierarchy hierarchy;
    private final TaskAssembler assembler;

    @Transactional(readOnly = true)
    public TaskResponse get(Long id) {
        return assembler.toResponse(hierarchy.require(id));
    }

    // ---------------------------------------------------------------
    // Entry and editing
    // ---------------------------------------------------------------

    public TaskResponse create(@Valid CreateTaskRequest request) {
        Task parent = request.parentId() == null ? null : hierarchy.require(request.parentId());
        hierarchy.requireCanTakeChildren(parent);
        Task task = Task.builder()
                .title(request.title().strip())
                .timeEstimateMinutes(request.timeEstimateMinutes())
                .uncertainty(request.uncertainty())
                .effort(request.effort())
                .requirements(copyOf(request.requirements()))
                .doneCondition(request.doneCondition())
                .urgency(request.urgency())
                .dueDate(request.dueDate())
                .importance(request.importance())
                .context(findContext(request.contextId()))
                .build();
        addNew(task, parent);
        afterPiecesChanged(parent);
        return assembler.toResponse(task);
    }

    /** Creates all the subtasks of a bulk entry at once. */
    public SplitResponse split(Long parentId, @Valid SplitRequest request) {
        Task parent = hierarchy.require(parentId);
        hierarchy.requireCanTakeChildren(parent);
        List<Task> created = new ArrayList<>();
        for (SplitRequest.Line line : request.lines()) {
            Task task = Task.builder()
                    .title(line.title().strip())
                    .timeEstimateMinutes(line.timeEstimateMinutes())
                    .urgency(line.urgency())
                    .importance(line.importance())
                    .context(findContext(line.contextId()))
                    .build();
            addNew(task, parent);
            created.add(task);
        }
        afterPiecesChanged(parent);
        TaskResponse parentResponse = assembler.toResponse(parent);
        return new SplitResponse(parentResponse, assembler.toResponses(created),
                parentResponse.timeEstimateMinutes() - parentResponse.displayedMinutes());
    }

    public TaskResponse update(Long id, @Valid UpdateTaskRequest request) {
        Task task = hierarchy.require(id);
        if (request.version() != null && !Objects.equals(request.version(), task.getVersion())) {
            throw new StaleDataException("The task changed since it was loaded. Reload and try again.");
        }
        boolean estimateChanged = !Objects.equals(task.getTimeEstimateMinutes(), request.timeEstimateMinutes());
        task.setTitle(request.title().strip());
        task.setTimeEstimateMinutes(request.timeEstimateMinutes());
        task.setUncertainty(request.uncertainty());
        task.setEffort(request.effort());
        replaceRequirements(task, copyOf(request.requirements()));
        task.setDoneCondition(request.doneCondition());
        task.setUrgency(request.urgency());
        task.setDueDate(request.dueDate());
        task.setImportance(request.importance());
        task.setContext(findContext(request.contextId()));
        task.clearDismissals();
        if (estimateChanged) {
            hierarchy.clearMismatchDismissalFrom(task.getParent());
        }
        return assembler.toResponse(task);
    }

    /**
     * Deletes a task and everything below it.
     *
     * @param includeCompleted must be true when that would delete completed tasks
     */
    public void delete(Long id, boolean includeCompleted) {
        Task task = hierarchy.require(id);
        List<Task> subtree = taskRepository.findSubtreeIdsDeepestFirst(id)
                .stream()
                .map(hierarchy::require)
                .toList();
        if (!includeCompleted && subtree
                .stream()
                .anyMatch(t -> t.getStatus() == TaskStatus.DONE)) {
            throw new ConfirmationRequiredException("This would delete completed tasks. Confirm to delete them too.");
        }
        for (Task dependent : taskRepository.findDependents(id)) {
            dependent.getDependencies().remove(task);
            dependent.clearDismissals();
        }
        subtree.forEach(t -> t.getDependencies().clear());
        Task parent = task.getParent();
        if (parent != null) {
            parent.removeChild(task);
        }
        taskRepository.flush();
        // Children go before their parents, and each delete is flushed, to satisfy the parent foreign key.
        for (Task removed : subtree) {
            taskRepository.delete(removed);
            taskRepository.flush();
        }
        afterPiecesChanged(parent);
    }

    // ---------------------------------------------------------------
    // Status
    // ---------------------------------------------------------------

    /** Starts, completes or reopens a leaf. The parents follow. */
    public TaskResponse setStatus(Long id, @NotNull TaskStatus status) {
        Task task = hierarchy.require(id);
        if (!task.isLeaf()) {
            throw new BusinessRuleException(
                    "The status of a task with subtasks follows its subtasks and cannot be set by hand");
        }
        hierarchy.applyStatus(task, status);
        hierarchy.refreshStatusFrom(task.getParent());
        return assembler.toResponse(task);
    }

    public TaskResponse setMilestoneMark(Long id, @NotNull MilestoneMark mark) {
        Task task = hierarchy.require(id);
        if (task.isLeaf() || task.getStatus() != TaskStatus.DONE) {
            throw new BusinessRuleException("Only a completed task with subtasks can be a milestone");
        }
        task.setMilestoneMark(mark);
        return assembler.toResponse(task);
    }

    // ---------------------------------------------------------------
    // Flags
    // ---------------------------------------------------------------

    public TaskResponse dismissSplitFlag(Long id) {
        Task task = hierarchy.require(id);
        TaskResponse current = assembler.toResponse(task);
        if (current.complexity() == null || current.complexity().state() != FlagState.SPLIT_ME) {
            throw new BusinessRuleException("The task has no Split me flag to dismiss");
        }
        task.setSplitFlagDismissed(true);
        return assembler.toResponse(task);
    }

    public TaskResponse dismissMismatchFlag(Long id) {
        Task task = hierarchy.require(id);
        TaskResponse current = assembler.toResponse(task);
        if (current.mismatch() == null || !current.mismatch().flagged()) {
            throw new BusinessRuleException("The task has no Estimate mismatch flag to dismiss");
        }
        task.setMismatchFlagDismissed(true);
        return assembler.toResponse(task);
    }

    /** Resolves a mismatch by taking the children's total as the parent's new estimate. */
    public TaskResponse acceptChildrenTotal(Long id) {
        Task task = hierarchy.require(id);
        if (task.isLeaf()) {
            throw new BusinessRuleException("The task has no subtasks to total");
        }
        long total = assembler.toResponse(task).displayedMinutes();
        if (total > MAX_ESTIMATE_MINUTES) {
            throw new BusinessRuleException("The pieces total %d min, above the longest allowed estimate of %d min"
                    .formatted(total, MAX_ESTIMATE_MINUTES));
        }
        task.setTimeEstimateMinutes((int) total);
        task.clearDismissals();
        return assembler.toResponse(task);
    }

    // ---------------------------------------------------------------
    // Dependencies
    // ---------------------------------------------------------------

    /** Replaces the tasks that must finish before this one. */
    public TaskResponse setDependencies(Long id, @NotNull Set<@NotNull Long> dependencyIds) {
        Task task = hierarchy.require(id);
        List<Task> dependencies = dependencyIds
                .stream()
                .map(hierarchy::require)
                .toList();
        for (Task dependency : dependencies) {
            if (dependency.equals(task)) {
                throw new BusinessRuleException("A task cannot depend on itself");
            }
            if (!TaskHierarchy.areSiblings(task, dependency)) {
                throw new BusinessRuleException("A task can depend only on tasks with the same parent");
            }
        }
        task.getDependencies().retainAll(dependencies);
        task.getDependencies().addAll(dependencies);
        TaskHierarchy.requireNoDependencyCycle(List.of(task));
        task.clearDismissals();
        return assembler.toResponse(task);
    }

    // ---------------------------------------------------------------
    // Reorganizing
    // ---------------------------------------------------------------

    /** Moves a task under another parent or to the top level, or reorders it among its siblings. */
    public TaskResponse move(Long id, @Valid MoveTaskRequest request) {
        Task task = hierarchy.require(id);
        Task oldParent = task.getParent();
        Task newParent = request.newParentId() == null ? null : hierarchy.require(request.newParentId());
        boolean parentChanged = !Objects.equals(oldParent, newParent);

        if (parentChanged) {
            for (Task ancestor = newParent; ancestor != null; ancestor = ancestor.getParent()) {
                if (ancestor.equals(task)) {
                    throw new BusinessRuleException("A task cannot be moved under itself or one of its own subtasks");
                }
            }
            hierarchy.requireCanTakeChildren(newParent);
            clearDependencyLinks(task, request.confirmClearDependencies());
            if (oldParent != null) {
                oldParent.removeChild(task);
            }
        }

        List<Task> siblings = hierarchy.childrenOf(newParent);
        siblings.remove(task);
        int index = request.position() == null ? siblings.size() : Math.min(request.position(), siblings.size());
        siblings.add(index, task);
        for (int i = 0; i < siblings.size(); i++) {
            siblings.get(i).setPosition(i);
        }

        if (parentChanged) {
            if (newParent != null) {
                newParent.addChild(task);
            }
            task.clearDismissals();
            afterPiecesChanged(oldParent);
            afterPiecesChanged(newParent);
        }
        return assembler.toResponse(task);
    }

    /**
     * Merges one task into another and deletes the first. Both must be unfinished tasks without
     * subtasks, under the same parent or both at the top level. Estimates are added, requirements and
     * dependency links combined, and the higher uncertainty and effort kept. The target's own title and
     * other attributes win.
     */
    public TaskResponse merge(Long sourceId, Long targetId) {
        Task source = hierarchy.require(sourceId);
        Task target = hierarchy.require(targetId);
        requireMergeable(source, target);

        int minutes = source.getTimeEstimateMinutes() + target.getTimeEstimateMinutes();
        if (minutes > MAX_ESTIMATE_MINUTES) {
            throw new BusinessRuleException("The merged estimate would be longer than " + MAX_ESTIMATE_MINUTES + " min");
        }
        List<String> requirements = new ArrayList<>(target.getRequirements());
        source.getRequirements()
                .stream()
                .filter(r -> !requirements.contains(r))
                .forEach(requirements::add);
        if (requirements.size() > MAX_REQUIREMENTS) {
            throw new BusinessRuleException("The merged task would have more than " + MAX_REQUIREMENTS + " requirements");
        }

        target.setTimeEstimateMinutes(minutes);
        target.setUncertainty(higher(source.getUncertainty(), target.getUncertainty()));
        target.setEffort(higher(source.getEffort(), target.getEffort()));
        replaceRequirements(target, requirements);
        if (target.getDoneCondition() == null) {
            target.setDoneCondition(source.getDoneCondition());
        }
        if (target.getUrgency() == null) {
            target.setUrgency(source.getUrgency());
        }
        if (target.getImportance() == null) {
            target.setImportance(source.getImportance());
        }
        if (target.getDueDate() == null) {
            target.setDueDate(source.getDueDate());
        }
        if (target.getContext() == null) {
            target.setContext(source.getContext());
        }
        if (source.getStatus() == TaskStatus.IN_PROGRESS) {
            hierarchy.applyStatus(target, TaskStatus.IN_PROGRESS);
        }
        mergeDependencyLinks(source, target);
        target.clearDismissals();

        Task parent = source.getParent();
        if (parent != null) {
            parent.removeChild(source);
        }
        taskRepository.delete(source);
        taskRepository.flush();
        afterPiecesChanged(parent);
        return assembler.toResponse(target);
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    private void addNew(Task task, Task parent) {
        task.setPosition(hierarchy.nextPosition(parent));
        fillDefaults(task, parent);
        if (parent != null) {
            parent.addChild(task);
        }
        taskRepository.save(task);
    }

    private void fillDefaults(Task task, Task parent) {
        EntryDefaults entry = preferencesService.current().getEntry();
        boolean inherit = parent != null && entry.isSubtasksInheritAttributes();
        if (task.getUrgency() == null) {
            task.setUrgency(inherit ? parent.getUrgency() : entry.getDefaultUrgency());
        }
        if (task.getImportance() == null) {
            task.setImportance(inherit ? parent.getImportance() : entry.getDefaultImportance());
        }
        if (task.getContext() == null) {
            task.setContext(inherit ? parent.getContext() : entry.getDefaultContext());
        }
    }

    /** Call with the parent whose set of children, or their estimates, changed. */
    private void afterPiecesChanged(Task parent) {
        hierarchy.refreshStatusFrom(parent);
        hierarchy.clearMismatchDismissalFrom(parent);
    }

    private void clearDependencyLinks(Task task, boolean confirmed) {
        List<Task> dependents = taskRepository.findDependents(task.getId());
        if (task.getDependencies().isEmpty() && dependents.isEmpty()) {
            return;
        }
        if (!confirmed) {
            throw new ConfirmationRequiredException(
                    "Moving this task to a new parent clears its dependency links. Confirm to continue.");
        }
        task.getDependencies().clear();
        for (Task dependent : dependents) {
            dependent.getDependencies().remove(task);
            dependent.clearDismissals();
        }
    }

    private void mergeDependencyLinks(Task source, Task target) {
        target.getDependencies().addAll(source.getDependencies());
        target.getDependencies().remove(source);
        target.getDependencies().remove(target);
        for (Task dependent : taskRepository.findDependents(source.getId())) {
            dependent.getDependencies().remove(source);
            if (!dependent.equals(target)) {
                dependent.getDependencies().add(target);
            }
        }
        source.getDependencies().clear();
        TaskHierarchy.requireNoDependencyCycle(List.of(target));
    }

    private static void requireMergeable(Task source, Task target) {
        if (source.equals(target)) {
            throw new BusinessRuleException("A task cannot be merged with itself");
        }
        if (!source.isLeaf() || !target.isLeaf()) {
            throw new BusinessRuleException("Only tasks without subtasks can be merged");
        }
        if (source.getStatus() == TaskStatus.DONE || target.getStatus() == TaskStatus.DONE) {
            throw new BusinessRuleException("Completed tasks cannot be merged");
        }
        if (!Objects.equals(source.getParent(), target.getParent())) {
            throw new BusinessRuleException("Only tasks with the same parent can be merged");
        }
    }

    private TaskContext findContext(Long id) {
        return id == null ? null : contextRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Context " + id + " does not exist"));
    }

    private static void replaceRequirements(Task task, List<String> requirements) {
        if (!task.getRequirements().equals(requirements)) {
            task.getRequirements().clear();
            task.getRequirements().addAll(requirements);
        }
    }

    private static List<String> copyOf(List<String> requirements) {
        return requirements == null ? new ArrayList<>() : new ArrayList<>(requirements);
    }

    private static Integer higher(Integer a, Integer b) {
        if (a == null || b == null) {
            return a == null ? b : a;
        }
        return Math.max(a, b);
    }
}
