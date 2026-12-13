package com.jinxed.tasksplitter.dto;

import jakarta.validation.constraints.NotNull;

import java.util.Set;

/** @param dependencyIds every task that must finish first; empty clears them all */
public record DependenciesRequest(@NotNull Set<@NotNull Long> dependencyIds) {
}
