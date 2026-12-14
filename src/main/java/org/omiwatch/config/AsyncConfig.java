package org.omiwatch.config;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * A small, bounded thread pool for outgoing WhatsApp messages, so a slow Twilio
 * API never holds the webhook thread or the single database connection.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);

    /**
     * 2 sender threads, up to 500 queued messages. Beyond that the task is
     * refused: a WARN is logged (no phone or text) and execute() throws
     * TaskRejectedException, so callers that care (Broadcaster) can log which
     * alert was dropped. A refused @Async send (OutboundDispatcher, coordinator
     * prompt) is logged by Spring after commit and never affects the webhook reply.
     * On shutdown, queued messages get up to 30 s to finish.
     */
    @Bean(name = "outboundExecutor")
    public Executor outboundExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("outbound-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.setRejectedExecutionHandler((task, pool) -> {
            log.warn("Outgoing message dropped: send queue full.");
            throw new RejectedExecutionException("send queue full");
        });
        executor.initialize();
        return executor;
    }
}
