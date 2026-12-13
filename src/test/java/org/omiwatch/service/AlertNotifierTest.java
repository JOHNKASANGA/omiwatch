package org.omiwatch.service;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.omiwatch.config.CoordinatorProperties;
import org.omiwatch.domain.Alert;
import org.omiwatch.messaging.OutboundDispatcher;

/** With no coordinator configured, a new alert queues no message. */
class AlertNotifierTest {

    @Test
    void noCoordinatorNoPrompt() {
        OutboundDispatcher outbound = mock(OutboundDispatcher.class);
        new AlertNotifier(new CoordinatorProperties(""), outbound, mock(Messages.class))
                .alertCreated(new Alert("A", "test"));
        verify(outbound, never()).queue(anyString(), anyString());
    }

    /** A malformed coordinator number counts as not configured. */
    @Test
    void malformedCoordinatorNoPrompt() {
        OutboundDispatcher outbound = mock(OutboundDispatcher.class);
        new AlertNotifier(new CoordinatorProperties("+2348012345678 "), outbound, mock(Messages.class))
                .alertCreated(new Alert("A", "test"));
        verify(outbound, never()).queue(anyString(), anyString());
    }
}
