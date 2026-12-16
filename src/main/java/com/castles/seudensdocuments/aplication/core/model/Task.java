package com.castles.seudensdocuments.aplication.core.model;

import com.castles.seudensdocuments.aplication.core.model.enums.TaskStatus;
import com.castles.seudensdocuments.aplication.core.model.enums.TaskType;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "task")
@Getter
@Setter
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


}
