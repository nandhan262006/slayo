package com.slayo.auth.events.service;

import com.slayo.auth.events.model.Event;
import com.slayo.auth.events.repository.EventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * Periodic reconciliation: every few minutes, events whose Drive folder has not
 * been checked recently are queued for background sync. This keeps public and
 * OAuth folders up to date without any browser polling Drive.
 */
@Component
public class EventSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(EventSyncScheduler.class);

    private final EventRepository events;
    private final EventSyncService syncService;
    private final long intervalMs;

    public EventSyncScheduler(
            EventRepository events,
            EventSyncService syncService,
            @Value("${slayo.events.sync-interval-ms:300000}") long intervalMs) {
        this.events = events;
        this.syncService = syncService;
        this.intervalMs = intervalMs;
    }

    @Scheduled(
            initialDelayString = "${slayo.events.sync-initial-delay-ms:60000}",
            fixedDelayString = "${slayo.events.sync-interval-ms:300000}")
    public void reconcile() {
        OffsetDateTime cutoff = OffsetDateTime.now().minus(Duration.ofMillis(intervalMs));
        int queued = 0;
        for (Event event : events.findAll()) {
            OffsetDateTime last = event.getLastSyncedAt();
            if (last == null || last.isBefore(cutoff)) {
                syncService.syncAsync(event.getId());
                queued++;
            }
        }
        if (queued > 0) {
            log.info("Queued {} event(s) for Drive synchronization", queued);
        }
    }
}
