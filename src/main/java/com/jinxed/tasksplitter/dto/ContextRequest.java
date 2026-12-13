package com.jinxed.tasksplitter.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContextRequest(@NotBlank @Size(max = 50) String name) {
}
