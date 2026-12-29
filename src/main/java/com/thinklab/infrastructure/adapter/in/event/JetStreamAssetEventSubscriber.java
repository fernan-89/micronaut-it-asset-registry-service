package com.thinklab.infrastructure.adapter.in.event;

import com.thinklab.kit.events.EventConsumers;
import io.micronaut.context.annotation.Requires;
import io.micronaut.context.event.ApplicationEventListener;
import io.micronaut.context.event.StartupEvent;
import jakarta.inject.Singleton;

/**
 * Hands every message of {@value #SUBJECT} to {@link WorkOrderEventHandler}, which Asset maintenance status depends on. The subscription, the
 * redelivery and the messages that cannot be processed ({@code parked_events}) are the kit's (kit ADR-009).
 */
@Singleton
@Requires(property = "thinklab.events.enabled", value = "true")
public class JetStreamAssetEventSubscriber implements ApplicationEventListener<StartupEvent> {

    /** The broker remembers how far this consumer read by this name. */
    static final String DURABLE = "it-asset-registry-worker";
    static final String SUBJECT = "it-hardware-maintenance.workorder.*";

    private final EventConsumers consumers;
    private final WorkOrderEventHandler eventHandler;

    public JetStreamAssetEventSubscriber(EventConsumers consumers, WorkOrderEventHandler eventHandler) {
        this.consumers = consumers;
        this.eventHandler = eventHandler;
    }

    @Override
    public void onApplicationEvent(StartupEvent event) {
        consumers.subscribe(DURABLE, SUBJECT, eventHandler::handle);
    }
}
