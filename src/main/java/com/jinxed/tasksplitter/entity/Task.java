package com.jinxed.tasksplitter.entity;

import com.jinxed.tasksplitter.entity.enums.Level;
import com.jinxed.tasksplitter.entity.enums.MilestoneMark;
import com.jinxed.tasksplitter.entity.enums.TaskStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A node in the task tree. A task with no children is a leaf and is directly actionable.
 * <p>
 * Scores and flags are derived on read and never stored here; only the dismissal markers are.
 * Rules that need other rows (siblings-only dependencies, no cycles, derived parent status)
 * belong in the service layer.
 */
@Entity
@Table(name = "task", indexes = {
        @Index(name = "idx_task_parent", columnList = "parent_id"),
        @Index(name = "idx_task_status", columnList = "status"),
        @Index(name = "idx_task_completed_at", columnList = "completed_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString(onlyExplicitlyIncluded = true)
public class Task extends BaseEntity {

    public static final int MIN_SCALE = 1;
    public static final int MAX_SCALE = 3;

    // ---------------------------------------------------------------
    // Required fields
    // ---------------------------------------------------------------

    @ToString.Include
    @NotBlank
    @Size(max = 255)
    @Column(name = "title", nullable = false)
    private String title;

    /** The user's own estimate in minutes. Kept even after splitting, for the mismatch check. */
    @ToString.Include
    @NotNull
    @Min(1)
    @Max(10_080) // one week
    @Column(name = "time_estimate_minutes", nullable = false)
    private Integer timeEstimateMinutes;

    @ToString.Include
    @NotNull
    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(name = "status", nullable = false, length = 20)
    private TaskStatus status = TaskStatus.NOT_STARTED;

    // ---------------------------------------------------------------
    // Optional complexity inputs (blank = ignored by the analysis)
    // ---------------------------------------------------------------

    /** How unsure the user is about how to do it: 1 low, 3 high. */
    @Min(MIN_SCALE)
    @Max(MAX_SCALE)
    @Column(name = "uncertainty")
    private Integer uncertainty;

    /** How draining or unpleasant it feels: 1 low, 3 high. */
    @Min(MIN_SCALE)
    @Max(MAX_SCALE)
    @Column(name = "effort")
    private Integer effort;

    /** Things needed before starting (tools, info, people). */
    @ElementCollection
    @CollectionTable(name = "task_requirement",
            joinColumns = @JoinColumn(name = "task_id"),
            foreignKey = @ForeignKey(name = "fk_task_requirement_task"))
    @OrderColumn(name = "position")
    @Column(name = "description", nullable = false, length = 255)
    @Size(max = 20)
    @Builder.Default
    private List<@NotBlank @Size(max = 255) String> requirements = new ArrayList<>();

    // ---------------------------------------------------------------
    // Other optional attributes
    // ---------------------------------------------------------------

    /** A checkable statement of the expected outcome. */
    @Size(max = 1000)
    @Column(name = "done_condition", length = 1000)
    private String doneCondition;

    @Enumerated(EnumType.STRING)
    @Column(name = "urgency", length = 10)
    private Level urgency;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "importance", length = 10)
    private Level importance;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "context_id", foreignKey = @ForeignKey(name = "fk_task_context"))
    private TaskContext context;

    // ---------------------------------------------------------------
    // Tree structure
    // ---------------------------------------------------------------

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id", foreignKey = @ForeignKey(name = "fk_task_parent"))
    private Task parent;

    @OneToMany(mappedBy = "parent")
    @OrderBy("position ASC, id ASC")
    @Builder.Default
    private List<Task> children = new ArrayList<>();

    /** Order among siblings. */
    @NotNull
    @Min(0)
    @Builder.Default
    @Column(name = "position", nullable = false)
    private Integer position = 0;

    /** Sibling tasks that must finish before this one. */
    @ManyToMany
    @JoinTable(name = "task_dependency",
            joinColumns = @JoinColumn(name = "task_id"),
            inverseJoinColumns = @JoinColumn(name = "depends_on_task_id"),
            foreignKey = @ForeignKey(name = "fk_task_dependency_task"),
            inverseForeignKey = @ForeignKey(name = "fk_task_dependency_depends_on"))
    @Builder.Default
    private Set<Task> dependencies = new HashSet<>();

    // ---------------------------------------------------------------
    // Completion and milestones
    // ---------------------------------------------------------------

    @Column(name = "completed_at")
    private Instant completedAt;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(name = "milestone_mark", nullable = false, length = 10)
    private MilestoneMark milestoneMark = MilestoneMark.AUTO;

    // ---------------------------------------------------------------
    // Flag dismissals (cleared whenever the task is edited)
    // ---------------------------------------------------------------

    @Builder.Default
    @Column(name = "split_flag_dismissed", nullable = false)
    private boolean splitFlagDismissed = false;

    @Builder.Default
    @Column(name = "mismatch_flag_dismissed", nullable = false)
    private boolean mismatchFlagDismissed = false;

    // ---------------------------------------------------------------
    // Validation rules that only need this row
    // ---------------------------------------------------------------

    @AssertTrue(message = "a task cannot be its own parent")
    private boolean isNotOwnParent() {
        return parent == null || parent != this;
    }

    @AssertTrue(message = "a task cannot depend on itself")
    private boolean isNotSelfDependent() {
        return dependencies == null || !dependencies.contains(this);
    }

    @AssertTrue(message = "completedAt must be set only when status is DONE")
    private boolean isCompletionConsistent() {
        return (status == TaskStatus.DONE) == (completedAt != null);
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    public boolean isLeaf() {
        return children == null || children.isEmpty();
    }

    public boolean isRoot() {
        return parent == null;
    }

    /** Requirements plus dependencies, as counted by the complexity analysis. */
    public int requirementCount() {
        return requirements.size() + dependencies.size();
    }

    public void addChild(Task child) {
        children.add(child);
        child.setParent(this);
    }

    public void removeChild(Task child) {
        children.remove(child);
        child.setParent(null);
    }

    /** Clears dismissed flags; call on every edit. */
    public void clearDismissals() {
        splitFlagDismissed = false;
        mismatchFlagDismissed = false;
    }
}
