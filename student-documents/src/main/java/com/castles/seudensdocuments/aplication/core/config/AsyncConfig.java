package com.castles.seudensdocuments.aplication.core.config;


import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {

    @Value("${app.tasks.threads}")
    private int THREADS_POOL_SIZE;

    @Value("${app.tasks.executor.await-termination-session}")
    private int AWAIT_TERMINATION_SECONDS;

    @Bean
    public ThreadPoolTaskExecutor taskExecutor(
            @Value("${app.tasks.executor.queue-capacity}") int threadCapacity){

        if(threadCapacity < 1){
            throw new IllegalArgumentException ("app.tasks.executor.qeue-capacity должна быть больше нуля");
        }

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        //Пул потоков
        executor.setCorePoolSize(THREADS_POOL_SIZE);
        executor.setMaxPoolSize(THREADS_POOL_SIZE);

        //Очередь
        executor.setQueueCapacity(threadCapacity);

        executor.setThreadNamePrefix("task-thread-");

        //Явное отклонение задания при перегрузке
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());

        //Завершение принятых заданий при остановке приложения
        executor.setWaitForTasksToCompleteOnShutdown(true);

        //Время ожидания завершения работы пула в секундах
        executor.setAwaitTerminationSeconds(AWAIT_TERMINATION_SECONDS);

        return executor;
    }

}
