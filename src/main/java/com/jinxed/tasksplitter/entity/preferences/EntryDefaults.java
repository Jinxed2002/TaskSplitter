package com.jinxed.tasksplitter.entity.preferences;

import com.jinxed.tasksplitter.entity.TaskContext;
import com.jinxed.tasksplitter.entity.enums.Level;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Defaults applied when a new task is created.
 * Quick-pick time buttons are stored on {@link UserPreferences} as a collection.
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class EntryDefaults {

    @Enumerated(EnumType.STRING)
    @Column(name = "default_urgency", length = 10)
    private Level defaultUrgency;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_importance", length = 10)
    private Level defaultImportance;

    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_context_id", foreignKey = @ForeignKey(name = "fk_preferences_default_context"))
    private TaskContext defaultContext;

    /** Whether new subtasks copy the parent's context, urgency and importance. */
    @Builder.Default
    @Column(name = "subtasks_inherit_attributes", nullable = false)
    private boolean subtasksInheritAttributes = true;
}
