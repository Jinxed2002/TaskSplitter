package com.jinxed.tasksplitter.dto;

import com.jinxed.tasksplitter.entity.TaskContext;

public record ContextResponse(Long id, String name, int position) {

    public static ContextResponse from(TaskContext context) {
        return context == null ? null : new ContextResponse(context.getId(), context.getName(), context.getPosition());
    }
}
