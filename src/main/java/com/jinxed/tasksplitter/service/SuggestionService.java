package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.analysis.FlagReason;
import com.jinxed.tasksplitter.analysis.FlagState;
import com.jinxed.tasksplitter.dto.SuggestionRequest;
import com.jinxed.tasksplitter.dto.SuggestionResponse;
import com.jinxed.tasksplitter.dto.SuggestionResponse.Suggestion;
import com.jinxed.tasksplitter.dto.TaskResponse;
import com.jinxed.tasksplitter.entity.enums.Level;
import com.jinxed.tasksplitter.entity.enums.SuggestionOrdering;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import com.jinxed.tasksplitter.entity.preferences.SuggestionDefaults;
import com.jinxed.tasksplitter.repository.TaskRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** "What should I do now?" (scope section 3.4). */
@Service
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SuggestionService {

    private static final Comparator<TaskResponse> BY_DUE_DATE =
            Comparator.comparing(TaskResponse::dueDate, Comparator.nullsLast(Comparator.naturalOrder()));
    private static final Comparator<TaskResponse> BY_URGENCY =
            Comparator.comparing(TaskResponse::urgency, Comparator.nullsLast(Comparator.reverseOrder()));
    private static final Comparator<TaskResponse> BY_IMPORTANCE =
            Comparator.comparing(TaskResponse::importance, Comparator.nullsLast(Comparator.reverseOrder()));
    private static final Comparator<TaskResponse> BY_LENGTH =
            Comparator.comparingInt(TaskResponse::timeEstimateMinutes);

    private final TaskRepository taskRepository;
    private final TaskAssembler assembler;
    private final PreferencesService preferencesService;
    private final Clock clock;

    public SuggestionResponse suggest(@Valid SuggestionRequest request) {
        SuggestionDefaults defaults = preferencesService.current().getSuggestions();
        int available = request.availableMinutes() == null ? defaults.getDefaultAvailableMinutes() : request.availableMinutes();
        Comparator<TaskResponse> order = order(defaults.getOrdering());

        List<TaskResponse> candidates = assembler.toResponses(taskRepository.findAllOrdered()
                        .stream()
                        .filter(task -> task.getStatus() != TaskStatus.DONE)
                        .toList())
                .stream()
                .filter(task -> task.leaf() && !task.blocked() && fitsContext(task, request.contextId()))
                .sorted(order)
                .toList();

        List<Suggestion> suggestions = candidates
                .stream()
                .filter(task -> task.flagState() != FlagState.SPLIT_ME)
                .filter(task -> task.timeEstimateMinutes() <= available)
                .filter(task -> fitsEnergy(task, request.energy()))
                .map(task -> new Suggestion(task, reason(task, available)))
                .toList();
        // Not limited by time or energy: those are what make a task need splitting, so it would vanish here.
        List<Suggestion> needsSplitting = candidates
                .stream()
                .filter(task -> task.flagState() == FlagState.SPLIT_ME)
                .map(task -> new Suggestion(task, task.complexity().reasons()
                        .stream()
                        .map(FlagReason::message)
                        .collect(Collectors.joining("; "))))
                .toList();
        return new SuggestionResponse(available, suggestions, needsSplitting);
    }

    /** The preferred rule leads; the others follow in their standard order. */
    private static Comparator<TaskResponse> order(SuggestionOrdering ordering) {
        Comparator<TaskResponse> standard = BY_DUE_DATE
                .thenComparing(BY_URGENCY)
                .thenComparing(BY_IMPORTANCE)
                .thenComparing(BY_LENGTH)
                .thenComparing(TaskResponse::id);
        return switch (ordering) {
            case DUE_DATE_FIRST -> standard;
            case URGENCY_FIRST -> BY_URGENCY.thenComparing(standard);
            case SHORTEST_FIRST -> BY_LENGTH.thenComparing(standard);
        };
    }

    private static boolean fitsContext(TaskResponse task, Long contextId) {
        return contextId == null || task.context() == null || contextId.equals(task.context().id());
    }

    /** LOW, MEDIUM and HIGH energy match effort 1, 2 and 3. A blank effort always fits. */
    private static boolean fitsEnergy(TaskResponse task, Level energy) {
        return energy == null || task.effort() == null || task.effort() <= energy.ordinal() + 1;
    }

    private String reason(TaskResponse task, int available) {
        List<String> parts = new ArrayList<>();
        parts.add("Fits " + available + " min");
        if (task.dueDate() != null) {
            parts.add(dueText(task.dueDate()));
        }
        if (task.urgency() != null) {
            parts.add(task.urgency().name().toLowerCase(Locale.ROOT) + " urgency");
        }
        if (task.importance() != null) {
            parts.add(task.importance().name().toLowerCase(Locale.ROOT) + " importance");
        }
        return String.join(", ", parts);
    }

    private String dueText(LocalDate dueDate) {
        long days = ChronoUnit.DAYS.between(LocalDate.now(clock), dueDate);
        if (days < 0) {
            return "overdue by " + -days + (days == -1 ? " day" : " days");
        }
        if (days == 0) {
            return "due today";
        }
        return days == 1 ? "due tomorrow" : "due in " + days + " days";
    }
}
