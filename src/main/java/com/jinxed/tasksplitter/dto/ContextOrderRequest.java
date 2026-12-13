package com.jinxed.tasksplitter.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

/** @param contextIds every context id, in the new order */
public record ContextOrderRequest(@NotNull List<@NotNull Long> contextIds) {
}
