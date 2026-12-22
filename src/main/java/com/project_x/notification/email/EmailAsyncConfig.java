package com.project_x.notification.email;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * The thread pool that background emails run on ({@code @Async(EMAIL_EXECUTOR)}).
 *
 * <p>Two threads send; up to 500 emails wait in line behind them; only when
 * that line is full do extra threads start, up to four. On shutdown, queued
 * emails get up to 30 seconds to go out.</p>
 */
@Configuration(proxyBeanMethods = false)
public class EmailAsyncConfig {

    public static final String EMAIL_EXECUTOR = "emailExecutor";

    @Bean(EMAIL_EXECUTOR)
    public ThreadPoolTaskExecutor emailExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("email-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }
}
