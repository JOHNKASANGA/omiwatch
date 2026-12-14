package org.omiwatch.domain;

/**
 * Alert lifecycle: suggested by the rule (PENDING), then the coordinator replies
 * YES (APPROVED) or NO (REJECTED). A broadcast claims an APPROVED alert
 * (SENDING) so only one task sends it, and finishes with SENT.
 */
public enum AlertStatus { PENDING, APPROVED, SENDING, SENT, REJECTED }
