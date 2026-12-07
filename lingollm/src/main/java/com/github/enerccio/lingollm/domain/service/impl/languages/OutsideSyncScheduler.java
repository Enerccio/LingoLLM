package com.github.enerccio.lingollm.domain.service.impl.languages;

import com.github.enerccio.lingollm.domain.service.OutsideSyncService;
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

/**
 * Runs {@link OutsideSyncService#synchronizeAll()} in the background: first {@link #setInitialDelay a while} after the
 * application started, then every {@link #setInterval interval} (an hour) after the last round ended. Left out of the
 * tests (Spring profile {@code test}), which call the service themselves.
 */
public class OutsideSyncScheduler implements ApplicationListener<ContextRefreshedEvent>, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(OutsideSyncScheduler.class);

    @Autowired
    private OutsideSyncService outsideSyncService;

    private Duration interval = Duration.ofHours(1);
    private Duration initialDelay = Duration.ofMinutes(2);

    private ThreadPoolTaskScheduler scheduler;

    @Override
    public synchronized void onApplicationEvent(@NonNull ContextRefreshedEvent event) {
        if (scheduler != null) {
            return;
        }
        scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("outside-sync-");
        scheduler.setDaemon(true);
        scheduler.initialize();
        scheduler.scheduleWithFixedDelay(this::round, Instant.now().plus(initialDelay), interval);
        log.info("WaniKani and Bunpro are synchronized in the background every {}", interval);
    }

    private void round() {
        try {
            outsideSyncService.synchronizeAll();
        } catch (Throwable e) {
            log.error("Background synchronization with WaniKani and Bunpro failed", e);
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

    /** How long after the start of the application the first round starts (default two minutes). */
    public void setInitialDelay(Duration initialDelay) {
        this.initialDelay = initialDelay;
    }
}
