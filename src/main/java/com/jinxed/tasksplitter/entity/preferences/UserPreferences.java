package com.jinxed.tasksplitter.entity.preferences;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * All user settings (scope section 3.5). The app is single-user, so this table holds
 * exactly one row with id {@link #SINGLETON_ID}.
 * <p>
 * Use {@link #defaults()} to create the initial row or to reset preferences.
 */
@Entity
@Table(name = "user_preferences")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
@ToString
public class UserPreferences {

    public static final long SINGLETON_ID = 1L;

    @Id
    @Builder.Default
    @Column(name = "id", nullable = false, updatable = false)
    private Long id = SINGLETON_ID;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Valid
    @NotNull
    @Embedded
    @Builder.Default
    private ComplexityLimits limits = new ComplexityLimits();

    @Valid
    @NotNull
    @Embedded
    @Builder.Default
    private ScoringSettings scoring = new ScoringSettings();

    @Valid
    @NotNull
    @Embedded
    @Builder.Default
    private EstimateMismatchSettings mismatch = new EstimateMismatchSettings();

    @Valid
    @NotNull
    @Embedded
    @Builder.Default
    private EntryDefaults entry = new EntryDefaults();

    @Valid
    @NotNull
    @Embedded
    @Builder.Default
    private SuggestionDefaults suggestions = new SuggestionDefaults();

    @Valid
    @NotNull
    @Embedded
    @Builder.Default
    private DisplaySettings display = new DisplaySettings();

    /** Durations (minutes) offered as quick-pick buttons when entering a time estimate. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_preferences_quick_pick",
            joinColumns = @JoinColumn(name = "preferences_id"),
            foreignKey = @ForeignKey(name = "fk_quick_pick_preferences"))
    @OrderColumn(name = "position")
    @Column(name = "minutes", nullable = false)
    @NotEmpty
    @Size(max = 12)
    @Builder.Default
    private List<@NotNull @Min(1) @Max(1_440) Integer> quickPickMinutes = new ArrayList<>(defaultQuickPicks());

    /** A fresh set of preferences with every value at its documented default. */
    public static UserPreferences defaults() {
        return UserPreferences.builder().build();
    }

    /**
     * Resets every setting to its default, keeping the row's id and version.
     */
    public void resetToDefaults() {
        UserPreferences fresh = defaults();
        this.limits = fresh.limits;
        this.scoring = fresh.scoring;
        this.mismatch = fresh.mismatch;
        this.entry = fresh.entry;
        this.suggestions = fresh.suggestions;
        this.display = fresh.display;
        this.quickPickMinutes.clear();
        this.quickPickMinutes.addAll(fresh.quickPickMinutes);
    }

    private static List<Integer> defaultQuickPicks() {
        return List.of(5, 10, 15, 30, 45, 60);
    }
}
