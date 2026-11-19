package com.werkhaus.velvet.reservation.domain;

import java.security.SecureRandom;

/**
 * 8-character booking codes from a 32-symbol alphabet without look-alikes (no I, L, O, U):
 * 32^8 ≈ 1.1 × 10^12 combinations from a CSPRNG, so codes can't be guessed or enumerated, and
 * public endpoints never expose sequential IDs. Uniqueness is guaranteed by a unique index.
 */
public final class BookingCodes {

    public static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();

    private BookingCodes() {
    }

    public static String next() {
        char[] code = new char[8];
        for (int i = 0; i < code.length; i++) {
            code[i] = ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length()));
        }
        return new String(code);
    }

    /** What guests type: case-insensitive; I/L read as 1, O as 0. */
    public static String normalize(String typed) {
        if (typed == null) {
            return "";
        }
        return typed.trim().toUpperCase().replace('O', '0').replace('I', '1').replace('L', '1').replaceAll("[\\s-]", "");
    }
}
