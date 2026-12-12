package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.dto.DataExport;
import com.jinxed.tasksplitter.dto.DataExport.ContextData;
import com.jinxed.tasksplitter.dto.DataExport.TaskData;
import com.jinxed.tasksplitter.dto.PreferencesDto;
import com.jinxed.tasksplitter.entity.Task;
import com.jinxed.tasksplitter.entity.TaskContext;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import com.jinxed.tasksplitter.exception.BusinessRuleException;
import com.jinxed.tasksplitter.repository.TaskContextRepository;
import com.jinxed.tasksplitter.repository.TaskRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Export and import of all data (scope section 3.5). */
@Service
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DataTransferService {

    private final TaskRepository taskRepository;
    private final TaskContextRepository contextRepository;
    private final PreferencesService preferencesService;
    private final TaskHierarchy hierarchy;
    private final Clock clock;

    public DataExport exportAll() {
        return new DataExport(
                DataExport.FORMAT_VERSION,
                Instant.now(clock),
                preferencesService.get(),
                contextRepository.findAllOrdered()
                        .stream()
                        .map(c -> new ContextData(c.getId(), c.getName(), c.getPosition()))
                        .toList(),
                taskRepository.findAllOrdered()
                        .stream()
                        .map(DataTransferService::toData)
                        .toList());
    }

    /**
     * Replaces all tasks, contexts and preferences with the given data. The data is checked first, and
     * everything runs in one transaction, so a bad file changes nothing.
     */
    @Transactional
    public void replaceAll(@Valid DataExport data) {
        check(data);
        deleteEverything();

        Map<Long, TaskContext> contexts = new HashMap<>();
        for (ContextData c : data.contexts()) {
            contexts.put(c.id(), contextRepository.save(
                    TaskContext.builder().name(c.name().strip()).position(c.position()).build()));
        }
        contextRepository.flush();
        importPreferences(data.preferences(), contexts);

        Map<Long, Task> tasks = new HashMap<>();
        for (TaskData t : data.tasks()) {
            tasks.put(t.id(), toTask(t, contexts));
        }
        for (TaskData t : data.tasks()) {
            Task task = tasks.get(t.id());
            if (t.parentId() != null) {
                tasks.get(t.parentId()).addChild(task);
            }
        }
        // Parents before children, so every parent_id points to a saved row.
        Map<Long, TaskData> byId = byId(data);
        List<TaskData> topDown = data.tasks()
                .stream()
                .sorted(Comparator.comparingInt((TaskData t) -> depth(t, byId)))
                .toList();
        topDown.forEach(t -> taskRepository.save(tasks.get(t.id())));
        data.tasks().forEach(t -> t.dependencyIds()
                .forEach(id -> tasks.get(t.id()).getDependencies().add(tasks.get(id))));
        // Parent status is derived, so it is recalculated instead of trusted.
        topDown.reversed().forEach(t -> hierarchy.refreshStatusFrom(tasks.get(t.id()).getParent()));
        taskRepository.flush();
        data.tasks().forEach(t -> taskRepository.restoreCreatedAt(tasks.get(t.id()).getId(), t.createdAt()));
    }

    private void deleteEverything() {
        preferencesService.current().getEntry().setDefaultContext(null);
        taskRepository.deleteAllDependencies();
        taskRepository.deleteAllRequirements();
        taskRepository.detachAllFromParents();
        taskRepository.deleteAllTasks();
        contextRepository.deleteAllInBatch();
    }

    private void importPreferences(PreferencesDto p, Map<Long, TaskContext> contexts) {
        Long oldContextId = p.entry().defaultContextId();
        Long newContextId = oldContextId == null ? null : contexts.get(oldContextId).getId();
        preferencesService.update(new PreferencesDto(null,
                p.limits(),
                p.scoring(),
                p.mismatch(),
                new PreferencesDto.Entry(p.entry().defaultUrgency(),
                        p.entry().defaultImportance(),
                        newContextId,
                        p.entry().subtasksInheritAttributes()),
                p.suggestions(),
                p.display(),
                p.quickPickMinutes()));
    }

    // ---------------------------------------------------------------
    // Checks
    // ---------------------------------------------------------------

    private static void check(DataExport data) {
        if (data.formatVersion() != DataExport.FORMAT_VERSION) {
            throw invalid("unsupported format version " + data.formatVersion());
        }
        Set<Long> contextIds = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (ContextData c : data.contexts()) {
            if (!contextIds.add(c.id()) || !names.add(c.name().strip().toLowerCase(Locale.ROOT))) {
                throw invalid("context \"" + c.name() + "\" is listed twice");
            }
        }
        requireKnownContext(data.preferences().entry().defaultContextId(), contextIds);

        Map<Long, TaskData> byId = byId(data);
        for (TaskData t : data.tasks()) {
            requireKnownContext(t.contextId(), contextIds);
            if (t.parentId() != null && !byId.containsKey(t.parentId())) {
                throw invalid("task " + t.id() + " has an unknown parent");
            }
            if ((t.status() == TaskStatus.DONE) != (t.completedAt() != null)) {
                throw invalid("task " + t.id() + " must have a completion date exactly when it is done");
            }
            for (Long dependencyId : t.dependencyIds()) {
                TaskData dependency = byId.get(dependencyId);
                if (dependency == null || t.parentId() == null || !Objects.equals(dependency.parentId(), t.parentId())) {
                    throw invalid("task " + t.id() + " depends on a task that is not its sibling");
                }
            }
        }
        if (TaskHierarchy.hasCycle(byId.keySet(), id -> {
            Long parentId = byId.get(id).parentId();
            return parentId == null ? List.of() : List.of(parentId);
        })) {
            throw invalid("a task is its own ancestor");
        }
        if (TaskHierarchy.hasCycle(byId.keySet(), id -> byId.get(id).dependencyIds())) {
            throw invalid("the dependencies form a circle");
        }
    }

    private static Map<Long, TaskData> byId(DataExport data) {
        Map<Long, TaskData> byId = new HashMap<>();
        for (TaskData t : data.tasks()) {
            if (byId.put(t.id(), t) != null) {
                throw invalid("task " + t.id() + " is listed twice");
            }
        }
        return byId;
    }

    private static void requireKnownContext(Long id, Set<Long> known) {
        if (id != null && !known.contains(id)) {
            throw invalid("context " + id + " is missing");
        }
    }

    private static BusinessRuleException invalid(String problem) {
        return new BusinessRuleException("The file cannot be imported: " + problem);
    }

    private static int depth(TaskData task, Map<Long, TaskData> byId) {
        int depth = 0;
        for (Long id = task.parentId(); id != null; id = byId.get(id).parentId()) {
            depth++;
        }
        return depth;
    }

    // ---------------------------------------------------------------
    // Mapping
    // ---------------------------------------------------------------

    private static TaskData toData(Task t) {
        return new TaskData(
                t.getId(),
                t.getParent() == null ? null : t.getParent().getId(),
                t.getTitle(),
                t.getTimeEstimateMinutes(),
                t.getStatus(),
                t.getUncertainty(),
                t.getEffort(),
                List.copyOf(t.getRequirements()),
                t.getDoneCondition(),
                t.getUrgency(),
                t.getDueDate(),
                t.getImportance(),
                t.getContext() == null ? null : t.getContext().getId(),
                t.getPosition(),
                t.getDependencies().stream().map(Task::getId).sorted().toList(),
                t.getCreatedAt(),
                t.getCompletedAt(),
                t.getMilestoneMark(),
                t.isSplitFlagDismissed(),
                t.isMismatchFlagDismissed());
    }

    private static Task toTask(TaskData t, Map<Long, TaskContext> contexts) {
        return Task.builder()
                .title(t.title())
                .timeEstimateMinutes(t.timeEstimateMinutes())
                .status(t.status())
                .uncertainty(t.uncertainty())
                .effort(t.effort())
                .requirements(new ArrayList<>(t.requirements()))
                .doneCondition(t.doneCondition())
                .urgency(t.urgency())
                .dueDate(t.dueDate())
                .importance(t.importance())
                .context(t.contextId() == null ? null : contexts.get(t.contextId()))
                .position(t.position())
                .completedAt(t.completedAt())
                .milestoneMark(t.milestoneMark())
                .splitFlagDismissed(t.splitFlagDismissed())
                .mismatchFlagDismissed(t.mismatchFlagDismissed())
                .build();
    }
}
