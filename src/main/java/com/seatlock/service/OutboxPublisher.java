package com.seatlock.service;

import com.seatlock.entity.OutboxEvent;
import com.seatlock.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishing means logging for now. With a real broker delivery is at-least-once,
 * so consumers must ignore an event id they have already handled.
 */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outbox;

    public OutboxPublisher(OutboxEventRepository outbox) {
        this.outbox = outbox;
    }

    @Scheduled(fixedDelayString = "${seatlock.outbox.delay:PT2S}")
    @Transactional
    public void publish() {
        for (OutboxEvent event : outbox.lockNextBatch()) {
            log.info("Published event {} {}: {}", event.getId(), event.getEventType(), event.getPayload());
            event.setProcessed(true);
        }
    }
}
