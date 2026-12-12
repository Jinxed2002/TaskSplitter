package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.analysis.FlagState;
import com.jinxed.tasksplitter.dto.CompletedView;
import com.jinxed.tasksplitter.dto.ContextResponse;
import com.jinxed.tasksplitter.dto.CreateTaskRequest;
import com.jinxed.tasksplitter.dto.DataExport;
import com.jinxed.tasksplitter.dto.MoveTaskRequest;
import com.jinxed.tasksplitter.dto.PreferencesDto;
import com.jinxed.tasksplitter.dto.SplitRequest;
import com.jinxed.tasksplitter.dto.SplitRequest.Line;
import com.jinxed.tasksplitter.dto.SplitResponse;
import com.jinxed.tasksplitter.dto.SuggestionRequest;
import com.jinxed.tasksplitter.dto.SuggestionResponse;
import com.jinxed.tasksplitter.dto.TaskFilter;
import com.jinxed.tasksplitter.dto.TaskNode;
import com.jinxed.tasksplitter.dto.TaskResponse;
import com.jinxed.tasksplitter.dto.UpdateTaskRequest;
import com.jinxed.tasksplitter.entity.enums.Level;
import com.jinxed.tasksplitter.entity.enums.MilestoneMark;
import com.jinxed.tasksplitter.entity.enums.SuggestionOrdering;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import com.jinxed.tasksplitter.entity.preferences.UserPreferences;
import com.jinxed.tasksplitter.exception.BusinessRuleException;
import com.jinxed.tasksplitter.exception.ConfirmationRequiredException;
import com.jinxed.tasksplitter.exception.ResourceNotFoundException;
import com.jinxed.tasksplitter.exception.StaleDataException;
import com.jinxed.tasksplitter.repository.TaskRepository;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Not transactional on purpose: each service call runs in its own transaction, as it does in the app. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class ServiceLayerTest {

    @Autowired TaskService tasks;
    @Autowired TaskViewService views;
    @Autowired SuggestionService suggestions;
    @Autowired CompletedService completed;
    @Autowired PreferencesService preferences;
    @Autowired TaskContextService contexts;
    @Autowired DataTransferService data;
    @Autowired TaskRepository taskRepository;

    @BeforeEach
    void eraseEverything() {
        data.replaceAll(new DataExport(1, Instant.now(), PreferencesDto.from(UserPreferences.defaults()),
                List.of(), List.of()));
    }

    private TaskResponse add(Long parentId, String title, int minutes) {
        return tasks.create(CreateTaskRequest.of(parentId, title, minutes));
    }

    private SplitResponse split(Long parentId, int... minutes) {
        return tasks.split(parentId, new SplitRequest(Arrays.stream(minutes)
                .mapToObj(m -> Line.of("piece " + m, m)).toList()));
    }

    private TaskResponse edit(TaskResponse t, int minutes) {
        return tasks.update(t.id(), new UpdateTaskRequest(t.version(), t.title(), minutes, t.uncertainty(),
                t.effort(), t.requirements(), t.doneCondition(), t.urgency(), t.dueDate(), t.importance(),
                t.context() == null ? null : t.context().id()));
    }

    private static MoveTaskRequest to(Long parentId) {
        return new MoveTaskRequest(parentId, null, false);
    }

    // --- entry, editing, flags

    @Test
    void createNeedsOnlyTitleAndEstimate() {
        TaskResponse task = add(null, "  Reply  ", 10);
        assertThat(task.title()).isEqualTo("Reply");
        assertThat(task.flagState()).isEqualTo(FlagState.OK);
        assertThat(task.createdAt()).isNotNull();
        assertThatThrownBy(() -> add(null, " ", 10)).isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> tasks.get(-1L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void noRequirementsCountsAsZero() {
        TaskResponse task = add(null, "bare", 30);
        assertThat(task.complexity().score()).isCloseTo((0.35 * 2 + 0.20) / 0.55, within(1e-9));
        assertThat(task.flagState()).isEqualTo(FlagState.OK);
    }

    @Test
    void staleUpdateIsRejected() {
        TaskResponse task = add(null, "a", 10);
        assertThat(edit(task, 20).version()).isGreaterThan(task.version());
        assertThatThrownBy(() -> edit(task, 30)).isInstanceOf(StaleDataException.class);
    }

    @Test
    void dismissedSplitFlagReturnsOnEdit() {
        TaskResponse task = add(null, "big", 90);
        assertThat(task.flagState()).isEqualTo(FlagState.SPLIT_ME);
        TaskResponse dismissed = tasks.dismissSplitFlag(task.id());
        assertThat(dismissed.flagState()).isEqualTo(FlagState.OK);
        assertThat(edit(dismissed, 95).flagState()).isEqualTo(FlagState.SPLIT_ME);
        Long small = add(null, "small", 5).id();
        assertThatThrownBy(() -> tasks.dismissSplitFlag(small)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void changingALimitUpdatesFlagsAtOnce() {
        Long id = add(null, "a", 12).id();
        PreferencesDto p = preferences.get();
        p.limits().setMaxEffectiveMinutes(10);
        preferences.update(p);
        assertThat(tasks.get(id).flagState()).isEqualTo(FlagState.SPLIT_ME);
        preferences.reset();
        assertThat(tasks.get(id).flagState()).isEqualTo(FlagState.OK);
    }

    // --- splitting, rollups, mismatch

    @Test
    void splitInheritsAndReportsBudget() {
        ContextResponse phone = contexts.create("Phone");
        Long id = tasks.create(new CreateTaskRequest(null, "p", 90, null, null, null, null,
                Level.HIGH, LocalDate.now(), Level.LOW, phone.id())).id();
        SplitResponse result = split(id, 30, 60, 50);
        assertThat(result.remainingMinutes()).isEqualTo(-50);
        assertThat(result.parent().mismatch().message())
                .isEqualTo("Pieces total 140 min against an estimate of 90 min (+56%)");
        assertThat(result.parent().mismatchFlagged()).isTrue();
        assertThat(result.subtasks()).extracting(TaskResponse::position).containsExactly(0, 1, 2);
        TaskResponse sub = result.subtasks().get(1);
        assertThat(sub.flagState()).isEqualTo(FlagState.SPLIT_ME);
        assertThat(sub.urgency()).isEqualTo(Level.HIGH);
        assertThat(sub.importance()).isEqualTo(Level.LOW);
        assertThat(sub.context()).isEqualTo(phone);
        assertThat(sub.dueDate()).isNull();
    }

    @Test
    void inheritanceCanBeSwitchedOff() {
        PreferencesDto p = preferences.get();
        preferences.update(new PreferencesDto(null, p.limits(), p.scoring(), p.mismatch(),
                new PreferencesDto.Entry(Level.LOW, null, null, false), p.suggestions(), p.display(),
                List.of(5, 25)));
        assertThat(preferences.get().quickPickMinutes()).containsExactly(5, 25);
        TaskResponse parent = tasks.create(new CreateTaskRequest(null, "p", 10, null, null, null, null,
                Level.HIGH, null, Level.HIGH, null));
        TaskResponse child = add(parent.id(), "c", 5);
        assertThat(child.urgency()).isEqualTo(Level.LOW);
        assertThat(child.importance()).isNull();
    }

    @Test
    void dismissedMismatchReturnsWhenADeeperEstimateChanges() {
        Long root = add(null, "root", 90).id();
        Long mid = split(root, 140).subtasks().getFirst().id();
        TaskResponse leaf = split(mid, 140).subtasks().getFirst();
        assertThat(tasks.dismissMismatchFlag(root).mismatchFlagged()).isFalse();
        edit(tasks.get(leaf.id()), 150);
        assertThat(tasks.get(root).mismatchFlagged()).isTrue();
        assertThat(tasks.get(root).displayedMinutes()).isEqualTo(150);
        assertThat(tasks.acceptChildrenTotal(root).timeEstimateMinutes()).isEqualTo(150);
        assertThat(tasks.get(root).mismatchFlagged()).isFalse();
    }

    // --- derived status

    @Test
    void parentsFollowTheirChildren() {
        Long root = add(null, "root", 30).id();
        Long mid = split(root, 30).subtasks().getFirst().id();
        List<TaskResponse> leaves = split(mid, 10, 20).subtasks();
        assertThatThrownBy(() -> tasks.setStatus(mid, TaskStatus.DONE)).isInstanceOf(BusinessRuleException.class);

        tasks.setStatus(leaves.get(0).id(), TaskStatus.DONE);
        assertThat(tasks.get(root).status()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(tasks.get(root).doneLeafCount()).isEqualTo(1);
        TaskResponse last = tasks.setStatus(leaves.get(1).id(), TaskStatus.DONE);
        assertThat(tasks.get(root).status()).isEqualTo(TaskStatus.DONE);
        assertThat(tasks.get(root).completedAt()).isEqualTo(tasks.get(last.id()).completedAt());

        tasks.setStatus(last.id(), TaskStatus.NOT_STARTED);
        assertThat(tasks.get(root).status()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(tasks.get(root).completedAt()).isNull();

        tasks.delete(last.id(), false);
        assertThat(tasks.get(root).status()).isEqualTo(TaskStatus.DONE);
        assertThatThrownBy(() -> add(leaves.get(0).id(), "x", 5)).isInstanceOf(BusinessRuleException.class);
    }

    // --- dependencies

    @Test
    void dependenciesBlockSiblingsAndTheirDescendants() {
        Long root = add(null, "root", 30).id();
        List<TaskResponse> c = split(root, 10, 20).subtasks();
        Long first = c.get(0).id();
        Long second = c.get(1).id();
        Long deep = add(second, "deep", 5).id();
        assertThat(tasks.setDependencies(second, Set.of(first)).blocked()).isTrue();
        assertThat(tasks.get(deep).blocked()).isTrue();
        assertThatThrownBy(() -> tasks.setDependencies(first, Set.of(second))).isInstanceOf(BusinessRuleException.class);
        assertThat(tasks.get(first).dependencyIds()).isEmpty();
        assertThatThrownBy(() -> tasks.setDependencies(deep, Set.of(first))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> tasks.setDependencies(first, Set.of(first))).isInstanceOf(BusinessRuleException.class);

        // Plain edits of a task whose dependencies are not loaded must work too.
        edit(tasks.get(second), 25);
        contexts.remove(contexts.create("unused").id());
        tasks.setStatus(first, TaskStatus.DONE);
        assertThat(tasks.get(deep).blocked()).isFalse();
    }

    @Test
    void updatingATaskWithUnloadedDependenciesWorks() {
        Long root = add(null, "root", 30).id();
        List<TaskResponse> c = split(root, 10, 20).subtasks();
        ContextResponse ctx = contexts.create("Desk");
        tasks.setDependencies(c.get(1).id(), Set.of(c.get(0).id()));
        TaskResponse t = tasks.get(c.get(1).id());
        tasks.update(t.id(), new UpdateTaskRequest(null, "new", 20, 1, 1, List.of("pen"), null, null, null, null, ctx.id()));
        // Touches only the context column, so nothing else of the task is loaded.
        contexts.remove(ctx.id());
        assertThat(tasks.get(t.id()).context()).isNull();
        assertThat(tasks.get(t.id()).dependencyIds()).containsExactly(c.get(0).id());
    }

    // --- reorganizing

    @Test
    void moveNeedsConfirmationToClearDependencies() {
        Long root = add(null, "root", 30).id();
        List<TaskResponse> c = split(root, 10, 20).subtasks();
        tasks.setDependencies(c.get(1).id(), Set.of(c.get(0).id()));
        assertThatThrownBy(() -> tasks.move(c.get(0).id(), to(null))).isInstanceOf(ConfirmationRequiredException.class);
        TaskResponse moved = tasks.move(c.get(0).id(), new MoveTaskRequest(null, 0, true));
        assertThat(moved.parentId()).isNull();
        assertThat(tasks.get(c.get(1).id()).dependencyIds()).isEmpty();
        assertThat(views.tree(TaskFilter.none())).extracting(n -> n.task().id()).containsExactly(moved.id(), root);
        assertThat(tasks.get(root).displayedMinutes()).isEqualTo(20);
        Long other = c.get(1).id();
        assertThatThrownBy(() -> tasks.move(root, to(other))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void reorderKeepsDependencies() {
        Long root = add(null, "root", 30).id();
        List<TaskResponse> c = split(root, 10, 20, 30).subtasks();
        tasks.setDependencies(c.get(1).id(), Set.of(c.get(0).id()));
        tasks.move(c.get(2).id(), new MoveTaskRequest(root, 0, false));
        assertThat(views.tree(TaskFilter.none()).getFirst().children()).extracting(n -> n.task().id())
                .containsExactly(c.get(2).id(), c.get(0).id(), c.get(1).id());
        assertThat(tasks.get(c.get(1).id()).dependencyIds()).hasSize(1);
    }

    @Test
    void mergeCombinesSiblings() {
        Long root = add(null, "root", 30).id();
        List<TaskResponse> c = split(root, 10, 20, 30).subtasks();
        Long a = c.get(0).id();
        Long b = c.get(1).id();
        Long last = c.get(2).id();
        tasks.setDependencies(last, Set.of(a));
        TaskResponse merged = tasks.merge(a, b);
        assertThat(merged.timeEstimateMinutes()).isEqualTo(30);
        assertThat(tasks.get(last).dependencyIds()).containsExactly(b);
        assertThat(tasks.get(root).displayedMinutes()).isEqualTo(60);
        assertThatThrownBy(() -> tasks.get(a)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> tasks.merge(root, b)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void mergeThatWouldFormACircleChangesNothing() {
        Long root = add(null, "root", 30).id();
        List<TaskResponse> c = split(root, 10, 20, 30).subtasks();
        tasks.setDependencies(c.get(1).id(), Set.of(c.get(0).id()));
        tasks.setDependencies(c.get(2).id(), Set.of(c.get(1).id()));
        assertThatThrownBy(() -> tasks.merge(c.get(0).id(), c.get(2).id())).isInstanceOf(BusinessRuleException.class);
        assertThat(tasks.get(c.get(2).id()).timeEstimateMinutes()).isEqualTo(30);
    }

    @Test
    void deleteRemovesTheSubtreeAndGuardsCompletedTasks() {
        Long root = add(null, "root", 30).id();
        List<TaskResponse> c = split(root, 10, 20).subtasks();
        List<TaskResponse> deep = split(c.get(0).id(), 3, 4).subtasks();
        tasks.setDependencies(deep.get(1).id(), Set.of(deep.get(0).id()));
        tasks.setDependencies(c.get(1).id(), Set.of(c.get(0).id()));
        tasks.setStatus(deep.get(0).id(), TaskStatus.DONE);
        assertThatThrownBy(() -> tasks.delete(c.get(0).id(), false)).isInstanceOf(ConfirmationRequiredException.class);
        tasks.delete(c.get(0).id(), true);
        assertThat(tasks.get(c.get(1).id()).dependencyIds()).isEmpty();
        tasks.delete(root, false);
        assertThat(taskRepository.count()).isZero();
    }

    // --- views

    @Test
    void workingViewsHideCompletedTasksAndKeepAncestorsOfMatches() {
        Long root = add(null, "root", 30).id();
        List<TaskResponse> c = split(root, 10, 60, 5).subtasks();
        tasks.setDependencies(c.get(1).id(), Set.of(c.get(0).id()));
        tasks.setStatus(c.get(2).id(), TaskStatus.DONE);
        List<TaskNode> tree = views.tree(new TaskFilter(null, null, TaskFilter.Flag.SPLIT_ME));
        assertThat(tree).hasSize(1);
        assertThat(tree.getFirst().children()).extracting(n -> n.task().id()).containsExactly(c.get(1).id());
        assertThat(views.graph(TaskFilter.none()).nodes()).hasSize(3);
        assertThat(views.graph(TaskFilter.none()).edges()).hasSize(3);
        assertThat(views.matrix(TaskFilter.none())).hasSize(2);
    }

    // --- suggestions

    private TaskResponse full(String title, int minutes, Integer effort, Level urgency, LocalDate due, Long contextId) {
        return tasks.create(new CreateTaskRequest(null, title, minutes, null, effort, null, null, urgency, due,
                null, contextId));
    }

    private List<String> titles(SuggestionRequest request) {
        return suggestions.suggest(request).suggestions().stream().map(s -> s.task().title()).toList();
    }

    @Test
    void suggestionsAreFilteredOrderedAndExplained() {
        ContextResponse phone = contexts.create("Phone");
        ContextResponse desk = contexts.create("Desk");
        LocalDate today = LocalDate.now();
        full("plain", 5, null, null, null, null);
        full("urgent", 15, 2, Level.HIGH, null, phone.id());
        full("due", 20, 1, null, today.plusDays(1), phone.id());
        full("overdue", 10, 1, Level.LOW, today.minusDays(2), desk.id());
        full("long", 40, null, null, null, null);
        full("huge", 90, 3, null, null, null);

        assertThat(titles(new SuggestionRequest(20, null, null)))
                .containsExactly("overdue", "due", "urgent", "plain");
        assertThat(titles(new SuggestionRequest(20, phone.id(), Level.LOW))).containsExactly("due", "plain");
        SuggestionResponse all = suggestions.suggest(new SuggestionRequest(null, null, null));
        assertThat(all.availableMinutes()).isEqualTo(30);
        assertThat(all.suggestions().getFirst().reason()).isEqualTo("Fits 30 min, overdue by 2 days, low urgency");
        assertThat(all.suggestions().get(1).reason()).isEqualTo("Fits 30 min, due tomorrow");
        assertThat(all.needsSplitting()).extracting(s -> s.task().title()).containsExactly("huge");

        PreferencesDto p = preferences.get();
        p.suggestions().setOrdering(SuggestionOrdering.SHORTEST_FIRST);
        preferences.update(p);
        assertThat(titles(new SuggestionRequest(20, null, null)))
                .containsExactly("plain", "overdue", "urgent", "due");
        p.suggestions().setOrdering(SuggestionOrdering.URGENCY_FIRST);
        preferences.update(new PreferencesDto(null, p.limits(), p.scoring(), p.mismatch(), p.entry(),
                p.suggestions(), p.display(), p.quickPickMinutes()));
        assertThat(titles(new SuggestionRequest(20, null, null)))
                .containsExactly("urgent", "overdue", "due", "plain");
    }

    // --- completed view

    @Test
    void largeCompletedParentsBecomeMilestones() {
        Long root = add(null, "Project", 240).id();
        List<TaskResponse> c = split(root, 120, 120).subtasks();
        c.forEach(t -> tasks.setStatus(t.id(), TaskStatus.DONE));
        CompletedView view = completed.view(null, null);
        assertThat(view.milestones()).hasSize(1);
        assertThat(view.milestones().getFirst().subtasks()).hasSize(2);
        assertThat(view.milestones().getFirst().totalMinutes()).isEqualTo(240);
        assertThat(view.milestones().getFirst().daysToCompletion()).isZero();
        assertThat(view.groups()).hasSize(1);
        assertThat(view.groups().getFirst().tasks()).hasSize(3);
        assertThat(view.groups().getFirst().startDate().getDayOfMonth()).isEqualTo(1);
        assertThat(completed.view("proj", null).groups().getFirst().tasks()).hasSize(1);

        tasks.setMilestoneMark(root, MilestoneMark.UNMARKED);
        assertThat(completed.view(null, null).milestones()).isEmpty();
        assertThatThrownBy(() -> tasks.setMilestoneMark(c.getFirst().id(), MilestoneMark.MARKED))
                .isInstanceOf(BusinessRuleException.class);
    }

    // --- contexts and preferences

    @Test
    void contextsAreUniqueOrderedAndRemovable() {
        ContextResponse phone = contexts.create(" Phone ");
        ContextResponse desk = contexts.create("Desk");
        assertThatThrownBy(() -> contexts.create("phone")).isInstanceOf(BusinessRuleException.class);
        assertThat(contexts.rename(phone.id(), "PHONE").name()).isEqualTo("PHONE");
        assertThat(contexts.reorder(List.of(desk.id(), phone.id()))).extracting(ContextResponse::id)
                .containsExactly(desk.id(), phone.id());
        PreferencesDto p = preferences.get();
        preferences.update(new PreferencesDto(null, p.limits(), p.scoring(), p.mismatch(),
                new PreferencesDto.Entry(null, null, phone.id(), true), p.suggestions(), p.display(),
                p.quickPickMinutes()));
        TaskResponse task = add(null, "call", 5);
        assertThat(task.context().id()).isEqualTo(phone.id());
        contexts.remove(phone.id());
        assertThat(tasks.get(task.id()).context()).isNull();
        assertThat(preferences.get().entry().defaultContextId()).isNull();
    }

    @Test
    void invalidOrStalePreferencesAreRejected() {
        PreferencesDto p = preferences.get();
        p.scoring().setTimeBand1Max(100);
        assertThatThrownBy(() -> preferences.update(p)).isInstanceOf(ConstraintViolationException.class);
        PreferencesDto fresh = preferences.get();
        assertThat(fresh.scoring().getTimeBand1Max()).isEqualTo(15);
        PreferencesDto stale = new PreferencesDto(fresh.version() + 5, fresh.limits(), fresh.scoring(),
                fresh.mismatch(), fresh.entry(), fresh.suggestions(), fresh.display(), fresh.quickPickMinutes());
        assertThatThrownBy(() -> preferences.update(stale)).isInstanceOf(StaleDataException.class);
    }

    // --- export and import

    @Test
    void exportRoundTrips() {
        ContextResponse phone = contexts.create("Phone");
        Long root = tasks.create(new CreateTaskRequest(null, "root", 30, 2, 1, List.of("a", "b"), "done", Level.HIGH,
                LocalDate.now(), Level.LOW, phone.id())).id();
        List<TaskResponse> c = split(root, 10, 20).subtasks();
        tasks.setDependencies(c.get(1).id(), Set.of(c.get(0).id()));
        tasks.setStatus(c.get(0).id(), TaskStatus.DONE);
        DataExport before = data.exportAll();

        data.replaceAll(before);
        DataExport after = data.exportAll();
        assertThat(after.tasks()).hasSize(3);
        assertThat(after.tasks()).usingRecursiveComparison()
                .ignoringFields("id", "parentId", "contextId", "dependencyIds").isEqualTo(before.tasks());
        TaskNode tree = views.tree(TaskFilter.none()).getFirst();
        assertThat(tree.task().context().name()).isEqualTo("Phone");
        assertThat(tree.children().getFirst().task().dependencyIds()).hasSize(1);

        // A broken file is refused and leaves the data alone.
        DataExport broken = new DataExport(1, Instant.now(), before.preferences(), List.of(), before.tasks());
        assertThatThrownBy(() -> data.replaceAll(broken)).isInstanceOf(BusinessRuleException.class);
        assertThat(taskRepository.count()).isEqualTo(3);
    }
}
