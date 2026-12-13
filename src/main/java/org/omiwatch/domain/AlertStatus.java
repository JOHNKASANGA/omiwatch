package org.omiwatch.domain;

/**
 * Alert lifecycle: suggested by the rule (PENDING), then the coordinator replies
 * YES (APPROVED, sent to residents in slice 8 -> SENT) or NO (REJECTED).
 */
public enum AlertStatus { PENDING, APPROVED, SENT, REJECTED }
