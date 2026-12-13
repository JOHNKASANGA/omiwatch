package org.omiwatch.domain;

/**
 * Where a person is in signup. Consent comes first but needs no step: a row is
 * only created after the person replies YES, so no number is stored without consent.
 */
public enum SignupStep { LANGUAGE, ZONE, DONE }
