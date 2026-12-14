package org.omiwatch.messaging;

/** Published when the coordinator approves an alert; triggers the broadcast after commit. */
public record AlertApproved(long alertId) {
}
