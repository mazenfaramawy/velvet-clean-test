package com.werkhaus.velvet.guest.service;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * BR-12: a guest is identified by phone, stored in E.164 (+201001234567). Whatever a guest or host
 * types ("0100 123 4567", "+20 100 123 4567", "00201001234567", "201001234567") becomes the same key,
 * so the same person is never two profiles. Numbers without a country code are read as Egyptian
 * (configurable for other markets).
 */
@Component
public class PhoneNumbers {

    private static final PhoneNumberUtil UTIL = PhoneNumberUtil.getInstance();

    private final String defaultRegion;

    public PhoneNumbers(@Value("${velvet.guest.default-phone-region:EG}") String defaultRegion) {
        this.defaultRegion = defaultRegion;
    }

    public String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw invalid();
        }
        String trimmed = raw.trim();
        String digits = trimmed.replaceAll("\\D", "");
        PhoneNumber number = parse(trimmed, defaultRegion);
        if (number == null || !UTIL.isValidNumber(number)) {
            // "201001234567" or "00201001234567": an international number typed without the "+"
            String international = digits.startsWith("00") ? digits.substring(2) : digits;
            number = parse("+" + international, null);
        }
        if (number == null || !UTIL.isValidNumber(number)) {
            throw invalid();
        }
        return UTIL.format(number, PhoneNumberUtil.PhoneNumberFormat.E164);
    }

    /** "+201001234567" → "+20******567": phone numbers never appear in full in logs. */
    public static String mask(String e164) {
        if (e164 == null || e164.length() < 7) {
            return "***";
        }
        return e164.substring(0, 3) + "*".repeat(e164.length() - 6) + e164.substring(e164.length() - 3);
    }

    private static PhoneNumber parse(String value, String region) {
        try {
            return UTIL.parse(value, region);
        } catch (NumberParseException e) {
            return null;
        }
    }

    private static BusinessRuleException invalid() {
        return new BusinessRuleException(ErrorCode.BR_12, "Enter a valid mobile number, e.g. 0100 123 4567",
                Map.of("phone", "is not a valid phone number"));
    }
}
