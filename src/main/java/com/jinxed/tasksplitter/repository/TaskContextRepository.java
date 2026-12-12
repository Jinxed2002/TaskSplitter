package com.jinxed.tasksplitter.repository;

import com.jinxed.tasksplitter.entity.TaskContext;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface TaskContextRepository extends JpaRepository<TaskContext, Long> {

    @Query("select c from TaskContext c order by c.position, c.id")
    List<TaskContext> findAllOrdered();

    Optional<TaskContext> findByNameIgnoreCase(String name);
}
