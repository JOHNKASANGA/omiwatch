package org.omiwatch.service;

import org.omiwatch.config.CoordinatorProperties;
import org.omiwatch.domain.Alert;
import org.omiwatch.messaging.OutboundDispatcher;
import org.springframework.stereotype.Service;

/** Tells the coordinator about a new PENDING alert (sent after the transaction commits). */
@Service
public class AlertNotifier {

    private final CoordinatorProperties coordinator;
    private final OutboundDispatcher outbound;
    private final Messages messages;

    public AlertNotifier(CoordinatorProperties coordinator, OutboundDispatcher outbound, Messages messages) {
        this.coordinator = coordinator;
        this.outbound = outbound;
        this.messages = messages;
    }

    /** Queues "Zone A: <reason>. Reply YES 12 or NO 12." for the coordinator, if one is set. */
    public void alertCreated(Alert alert) {
        if (!coordinator.isConfigured()) {
            return;
        }
        outbound.queue(coordinator.phone(),
                messages.coordinator("coord.alert.prompt", alert.getZone(), alert.getReason(), alert.getId()));
    }
}
