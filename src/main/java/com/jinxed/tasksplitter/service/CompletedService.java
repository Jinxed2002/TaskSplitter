package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.dto.CompletedView;
import com.jinxed.tasksplitter.dto.CompletedView.Group;
import com.jinxed.tasksplitter.dto.CompletedView.MilestoneCard;
import com.jinxed.tasksplitter.dto.TaskResponse;
import com.jinxed.tasksplitter.entity.enums.CompletedGrouping;
import com.jinxed.tasksplitter.entity.enums.MilestoneMark;
import com.jinxed.tasksplitter.entity.preferences.DisplaySettings;
import com.jinxed.tasksplitter.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** The Completed view and its milestones (scope section 3.6). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompletedService {

    private final TaskRepository taskRepository;
    private final TaskAssembler assembler;
    private final PreferencesService preferencesService;
    private final Clock clock;

    /**
     * @param search    part of a title, ignoring case; null or blank for all
     * @param contextId null for all
     */
    public CompletedView view(String search, Long contextId) {
        DisplaySettings display = preferencesService.current().getDisplay();
        List<TaskResponse> completed = assembler.toResponses(taskRepository.findCompleted());
        List<TaskResponse> matching = completed
                .stream()
                .filter(task -> matches(task, search, contextId))
                .toList();

        Map<Long, List<TaskResponse>> byParent = completed
                .stream()
                .filter(task -> task.parentId() != null)
                .collect(Collectors.groupingBy(TaskResponse::parentId));

        List<MilestoneCard> milestones = matching
                .stream()
                .filter(task -> isMilestone(task, display.getMilestoneThresholdMinutes()))
                .map(task -> card(task, byParent.getOrDefault(task.id(), List.of())))
                .toList();

        // The query sorts newest first, so the groups come out newest first too.
        Map<LocalDate, List<TaskResponse>> groups = matching
                .stream()
                .collect(Collectors.groupingBy(task -> groupStart(task.completedAt(), display.getCompletedGrouping()), LinkedHashMap::new, Collectors.toList()));

        return new CompletedView(milestones, groups.entrySet()
                .stream()
                .map(entry -> new Group(entry.getKey(), entry.getValue())).toList());
    }

    private static boolean matches(TaskResponse task, String search, Long contextId) {
        if (contextId != null && (task.context() == null || !contextId.equals(task.context().id()))) {
            return false;
        }
        return search == null || search.isBlank()
                || task.title().toLowerCase(Locale.ROOT).contains(search.strip().toLowerCase(Locale.ROOT));
    }

    private static boolean isMilestone(TaskResponse task, int threshold) {
        if (task.leaf()) {
            return false;
        }
        return task.milestoneMark() == MilestoneMark.MARKED
                || (task.milestoneMark() == MilestoneMark.AUTO && task.displayedMinutes() >= threshold);
    }

    private MilestoneCard card(TaskResponse task, List<TaskResponse> children) {
        long days = ChronoUnit.DAYS.between(dateOf(task.createdAt()), dateOf(task.completedAt()));
        List<TaskResponse> ordered = children
                .stream()
                .sorted(Comparator.comparingInt(TaskResponse::position).thenComparing(TaskResponse::id))
                .toList();
        return new MilestoneCard(task.id(), task.title(), task.completedAt(), task.descendantCount(),
                task.displayedMinutes(), days, ordered);
    }

    private LocalDate groupStart(Instant completedAt, CompletedGrouping grouping) {
        LocalDate date = dateOf(completedAt);
        return switch (grouping) {
            case MONTH -> date.withDayOfMonth(1);
            case WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        };
    }

    private LocalDate dateOf(Instant instant) {
        return instant.atZone(clock.getZone()).toLocalDate();
    }
}
