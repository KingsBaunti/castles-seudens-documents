package com.castles.seudensdocuments.aplication.core.model;

import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.springframework.beans.factory.annotation.Value;

import java.time.LocalDateTime;

@Entity
@Table(name = "task")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@RequiredArgsConstructor
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "task_generator")
    @SequenceGenerator(name = "task_generator", sequenceName = "task_sequence", allocationSize = 50)
    private Long id;

    @NonNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TaskType taskType;

    @NonNull
    @Column(columnDefinition = "TEXT")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TaskStatus status = TaskStatus.NEW;

    @Column(length = 500)
    private String errorMessage;

    @Column(nullable = false)
    private int retryAttempts = 0;

    @CreationTimestamp
    private LocalDateTime createdAt;

    private LocalDateTime processingStartedAt;

    private LocalDateTime processedAt;

    @Version
    private long version;

    public void startProcessing(){
        if (this.status != TaskStatus.NEW){
            throw new IllegalStateException("Невозможно начать обработку задачи со статусом " + this.status);
        }

        this.status = TaskStatus.PROCESSING;
        this.processingStartedAt = LocalDateTime.now();
        this.processedAt = null;
    }

    public void complete(){

        finishAttempts();

        this.status = TaskStatus.COMPLETED;
        this.errorMessage = null;

    }

    public void fail(String message, int maxAttempts) {

        finishAttempts();

        this.retryAttempts++;

        this.status = retryAttempts >= maxAttempts
                ? TaskStatus.PERMANENTLY_FAILED
                : TaskStatus.FAILED;

        String text = (message == null || message.isBlank())
                ? "Ошибка обработчика"
                : message.replace('\0', ' ');

        if (text.codePointCount(0, text.length()) > 500) {
            this.errorMessage = text.substring(0, text.offsetByCodePoints(0, 500));
        } else {
            this.errorMessage = text;
        }
    }

    private void finishAttempts() {

        if (this.status != TaskStatus.PROCESSING) {
            throw new IllegalStateException(
                    "Задача " + id + " имеет статус " + status
            );
        }

        this.processedAt = LocalDateTime.now();
    }

    public void advanceRetry(LocalDateTime deadLine, int maxAttempts) {

        // Проверка зависшей задачи
        if (this.status == TaskStatus.PROCESSING) {

            if (this.processingStartedAt == null
                    || this.processingStartedAt.isBefore(deadLine)) {

                fail("Истекло время обработки задачи", maxAttempts);
            }

            return;
        }

        // Проверка статуса задачи
        if (this.status != TaskStatus.FAILED
                && this.status != TaskStatus.IN_RETRY) {
            return;
        }

        // Проверка максимального количества попыток
        if (this.retryAttempts >= maxAttempts) {

            this.status = TaskStatus.PERMANENTLY_FAILED;
            return;
        }

        // Подготовка к повторной попытке
        if (this.status == TaskStatus.FAILED) {

            this.status = TaskStatus.IN_RETRY;

        } else {

            this.status = TaskStatus.NEW;
        }
    }


}
