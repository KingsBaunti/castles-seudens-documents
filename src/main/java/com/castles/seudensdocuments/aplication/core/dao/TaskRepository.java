package com.castles.seudensdocuments.aplication.core.dao;

import com.castles.seudensdocuments.aplication.core.model.Task;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long> {

    @Query("""
            SELECT t.id
            FROM Task t
            WHERE t.status = :status
            ORDER BY t.createdAt ASC, t.id ASC
            """)
    List<Long> findOldestIds(@Param("status") TaskStatus status, Pageable pageable);

    //Блокируем задачу до завершения транзакции
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Task> findByIdAndStatus(Long id, TaskStatus taskStatus);


    //Получаем задачи для повторной обработки и восстанавливаем зависшие задачи
    @Query(value = """
            SELECT *
            FROM task
            WHERE status IN ('FAILED', 'IN_RETRY')
                OR (
                    status = 'PROCESSING'
                        AND(
                            processing_started_at IS NULL
                            OR processing_started_at < :deadLine
                            )
                    )
            ORDER BY created_at ASC, id ASC 
            LIMIT 10
            FOR UPDATE SKIP LOCKED                                                                                                   
            """, nativeQuery = true)
    List<Task> lockRetryCandidates(@Param("deadLine") LocalDateTime deadLine);

    //Task для повторного выполнения
    @Query(value = """
        SELECT id, version
            FROM task
                WHERE status IN('FAILED', 'IN_RETRY')
                    OR(
                        status = 'PROCESSING'
                            AND (
                                    processing_started_at IS NULL OR processing_started_at < :deadLine
                                )
                        )
                ORDER BY created_at ASC, id ASC 
                LIMIT 10
            """, nativeQuery = true)
    List<RetryCandidate> findRetryCandidates(@Param("deadLine") LocalDateTime deadLine);

    //Захват задачи для восстановления
    @Query(value = """
        SELECT *
        FROM task
        WHERE id = :id
          AND version = :version
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    Optional<Task> lockRetryCandidate(
            @Param("id") Long id,
            @Param("version") long version
    );

    //Проекция для получения ID и версии
    interface RetryCandidate{
        Long getId();

        Long getVersion();
    }

}
