package com.dentistry.treatments.internal;

import com.dentistry.shared.web.ApiException;
import java.util.regex.Pattern;

/**
 * Tooth numbers as dentists write them (FDI): the first digit is the quarter of the mouth, the second counts from the
 * middle. Adults have quarters 1-4 with 8 teeth each, children quarters 5-8 with 5 teeth each.
 */
final class Tooth {

    private static final Pattern FDI = Pattern.compile("[1-4][1-8]|[5-8][1-5]");

    private Tooth() {}

    static void check(String number) {
        if (number != null && !FDI.matcher(number).matches()) {
            throw ApiException.badRequest("invalid_tooth", "Not a tooth number");
        }
    }
}
