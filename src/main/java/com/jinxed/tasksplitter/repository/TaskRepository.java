package com.jinxed.tasksplitter.repository;

import com.jinxed.tasksplitter.entity.Task;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {

    /** Every task in display order, so grouping by parent keeps siblings sorted. */
    @EntityGraph(attributePaths = "context")
    @Query("select t from Task t order by t.position, t.id")
    List<Task> findAllOrdered();

    @Query("select t from Task t where t.parent is null order by t.position, t.id")
    List<Task> findRoots();

    /** Completed tasks, most recently completed first. */
    @EntityGraph(attributePaths = "context")
    @Query("select t from Task t where t.status = TaskStatus.DONE order by t.completedAt desc, t.id desc")
    List<Task> findCompleted();

    List<Task> findByContextId(Long contextId);

    /** Tasks that list the given task as a dependency. */
    @Query("select t from Task t join t.dependencies d where d.id = :taskId")
    List<Task> findDependents(@Param("taskId") Long taskId);

    /** Ids of a task and everything below it, deepest first. */
    @Query(nativeQuery = true, value = """
            WITH RECURSIVE tree(task_id, depth) AS (
                SELECT t.id, 0 FROM task t WHERE t.id = :rootId
                UNION ALL
                SELECT c.id, tree.depth + 1 FROM task c JOIN tree ON c.parent_id = tree.task_id
            )
            SELECT task_id FROM tree ORDER BY depth DESC, task_id
            """)
    List<Long> findSubtreeIdsDeepestFirst(@Param("rootId") Long rootId);

    /** Subtree totals for each given task. The collection must not be empty. */
    @Query(nativeQuery = true, value = """
            WITH RECURSIVE tree(root_id, task_id) AS (
                SELECT t.id, t.id FROM task t WHERE t.id IN (:rootIds)
                UNION ALL
                SELECT tree.root_id, c.id FROM task c JOIN tree ON c.parent_id = tree.task_id
            )
            SELECT tree.root_id AS "rootId",
                   SUM(CASE WHEN p.parent_id IS NULL THEN t.time_estimate_minutes ELSE 0 END) AS "totalMinutes",
                   SUM(CASE WHEN p.parent_id IS NULL THEN 1 ELSE 0 END) AS "leafCount",
                   SUM(CASE WHEN p.parent_id IS NULL AND t.status = 'DONE' THEN 1 ELSE 0 END) AS "doneLeafCount",
                   COUNT(*) - 1 AS "descendantCount"
            FROM tree
            JOIN task t ON t.id = tree.task_id
            LEFT JOIN (SELECT DISTINCT parent_id FROM task WHERE parent_id IS NOT NULL) p ON p.parent_id = t.id
            GROUP BY tree.root_id
            """)
    List<TaskRollup> findRollups(@Param("rootIds") Collection<Long> rootIds);

    // The rest is used only by the data import, which replaces everything.

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "DELETE FROM task_dependency")
    void deleteAllDependencies();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "DELETE FROM task_requirement")
    void deleteAllRequirements();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "UPDATE task SET parent_id = NULL")
    void detachAllFromParents();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = "DELETE FROM task")
    void deleteAllTasks();

    /** Restores the original date, which {@code @CreationTimestamp} would otherwise overwrite. */
    @Modifying(flushAutomatically = true)
    @Query(nativeQuery = true, value = "UPDATE task SET created_at = :createdAt WHERE id = :id")
    void restoreCreatedAt(@Param("id") Long id, @Param("createdAt") Instant createdAt);
}
