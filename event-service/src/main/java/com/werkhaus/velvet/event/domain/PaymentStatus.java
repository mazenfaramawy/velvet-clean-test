package com.werkhaus.velvet.event.domain;

/** NONE: nothing to pay (free tickets). UNPAID → PAID when staff take the money (at the door, until online payment). */
public enum PaymentStatus { NONE, UNPAID, PAID }
