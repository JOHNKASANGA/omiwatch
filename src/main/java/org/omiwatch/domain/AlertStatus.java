package org.omiwatch.domain;

/** Alert lifecycle: suggested by the rule, then approved and sent, or rejected. */
public enum AlertStatus { PENDING, SENT, REJECTED }
