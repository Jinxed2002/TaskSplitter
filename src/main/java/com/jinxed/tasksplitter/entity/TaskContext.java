package com.jinxed.tasksplitter.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Where or with what a task can be done (for example "Computer", "Phone", "Outside").
 * Kept as its own table so renaming a context updates every task that uses it.
 */
@Entity
@Table(name = "task_context",
        uniqueConstraints = @UniqueConstraint(name = "uk_task_context_name", columnNames = "name"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(onlyExplicitlyIncluded = true)
public class TaskContext extends BaseEntity {

    @ToString.Include
    @NotBlank
    @Size(max = 50)
    @Column(name = "name", nullable = false, length = 50)
    private String name;

    /** Display order in pickers and settings. */
    @NotNull
    @Min(0)
    @Builder.Default
    @Column(name = "position", nullable = false)
    private Integer position = 0;
}
