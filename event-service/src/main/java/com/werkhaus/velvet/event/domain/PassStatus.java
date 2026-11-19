package com.werkhaus.velvet.event.domain;

/** ISSUED → CHECKED_IN (once, BR-11) or ISSUED → REVOKED. */
public enum PassStatus { ISSUED, CHECKED_IN, REVOKED }
