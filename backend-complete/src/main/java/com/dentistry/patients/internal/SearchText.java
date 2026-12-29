package com.dentistry.patients.internal;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Cleans names and phone numbers for searching. In Arabic the same name is typed in several ways (أحمد, احمد), and a
 * phone number is written with spaces, with +20, or with Arabic digits. Both the saved text and the searched text go
 * through here, so they meet.
 */
final class SearchText {

    private SearchText() {}

    static String name(String text) {
        String letters = Normalizer.normalize(text, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "") // marks above and below letters: hamza, tashkeel, é -> e
                .replace("\u0640", "")    // the stretching line in مـحمد
                .replace('ٱ', 'ا').replace('ى', 'ي').replace('ة', 'ه');
        return letters.toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }

    /** Only digits, and Egypt's country code becomes the 0 people dial: +20 10… and 0020 10… are 010… */
    static String phone(String text) {
        String digits = digits(text);
        if (digits.startsWith("0020")) return digits.substring(4).replaceFirst("^0*", "0");
        if (text.strip().startsWith("+") && digits.startsWith("20")) return digits.substring(2).replaceFirst("^0*", "0");
        return digits;
    }

    private static String digits(String text) {
        var result = new StringBuilder();
        text.codePoints().filter(Character::isDigit).forEach(c -> result.append(Character.digit(c, 10)));
        return result.toString();
    }
}
