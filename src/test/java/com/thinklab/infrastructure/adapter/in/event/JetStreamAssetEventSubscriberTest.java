package com.thinklab.infrastructure.adapter.in.event;

import com.thinklab.kit.events.EventConsumers;
import com.thinklab.kit.events.EventHandler;
import io.micronaut.context.event.StartupEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JetStreamAssetEventSubscriberTest {

    @Test
    @DisplayName("subscribes at startup, under the name the broker already knows, and hands the message over")
    void subscribes() {
        EventConsumers consumers = mock(EventConsumers.class);
        WorkOrderEventHandler eventHandler = mock(WorkOrderEventHandler.class);
        ArgumentCaptor<EventHandler> subscribed = ArgumentCaptor.forClass(EventHandler.class);

        new JetStreamAssetEventSubscriber(consumers, eventHandler).onApplicationEvent(mock(StartupEvent.class));

        verify(consumers).subscribe(eq("it-asset-registry-worker"), eq("it-hardware-maintenance.workorder.*"), subscribed.capture());
        when(eventHandler.handle("thinklab.x", "{}")).thenReturn(Mono.empty());
        StepVerifier.create(subscribed.getValue().handle("thinklab.x", "{}")).verifyComplete();
        verify(eventHandler).handle("thinklab.x", "{}");
    }
}
