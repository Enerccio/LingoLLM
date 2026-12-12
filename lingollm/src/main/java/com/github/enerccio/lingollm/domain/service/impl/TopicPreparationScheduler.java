package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.lang.NonNull;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Runs {@link TopicGenerationService#prepareAll} every {@link #setInterval interval} (an hour; the service decides
 * which topics are due at that hour), the first time a while after the application started. Left out of the tests
 * (Spring profile {@code test}), which call the service themselves.
 */
public class TopicPreparationScheduler implements ApplicationListener<ContextRefreshedEvent>, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(TopicPreparationScheduler.class);

    @Autowired
    private TopicGenerationService topicGenerationService;

    @Autowired
    private StatisticsService statisticsService;

    private Duration interval = Duration.ofHours(1);
    private Duration initialDelay = Duration.ofMinutes(5);

    private ThreadPoolTaskScheduler scheduler;

    @Override
    public synchronized void onApplicationEvent(@NonNull ContextRefreshedEvent event) {
        if (scheduler != null) {
            return;
        }
        scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("topic-preparation-");
        scheduler.setDaemon(true);
        scheduler.initialize();
        scheduler.scheduleWithFixedDelay(this::round, Instant.now().plus(initialDelay), interval);
        log.info("The next lessons of topics are prepared in the background, checked every {}", interval);
    }

    private void round() {
        try {
            topicGenerationService.prepareAll(LocalDateTime.now(statisticsService.getClock()));
        } catch (Throwable e) {
            log.error("The overnight preparation of topics failed", e);
        }
    }

    @Override
    public synchronized void destroy() {
        if (scheduler != null) {
            scheduler.shutdown();
            scheduler = null;
        }
    }

    /** How long after a round the next one starts (default one hour). */
    public void setInterval(Duration interval) {
        this.interval = interval;
    }

    /** How long after the start of the application the first round starts (default five minutes). */
    public void setInitialDelay(Duration initialDelay) {
        this.initialDelay = initialDelay;
    }
}
