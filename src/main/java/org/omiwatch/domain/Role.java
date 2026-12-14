package org.omiwatch.domain;

/**
 * What a person can do: receive alerts (RESIDENT) or also submit reports
 * (REPORTER). COORDINATOR is reserved and unused: the coordinator is identified
 * by COORDINATOR_PHONE, not by a stored role (see DECISIONS, slice 7).
 */
public enum Role { RESIDENT, REPORTER, COORDINATOR }
