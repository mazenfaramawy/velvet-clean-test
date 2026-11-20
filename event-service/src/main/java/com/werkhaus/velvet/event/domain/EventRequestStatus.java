package com.werkhaus.velvet.event.domain;

/** PENDING → APPROVED (passes issued) or PENDING → REJECTED; an approved request can be CANCELLED by staff. */
public enum EventRequestStatus { PENDING, APPROVED, REJECTED, CANCELLED }
