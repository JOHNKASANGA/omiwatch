package org.omiwatch.service;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Normalises one-word replies (STOP, YES) so "Stop.", "yes!" or " YES " match,
 * while "stop 2" or "bus stop" do not. Only spaces and punctuation are removed;
 * letters and digits are kept.
 */
final class Commands {

    private Commands() {
    }

    /** NFKC-normalised, punctuation and spaces removed, upper case. */
    static String word(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
                .replaceAll("[^\\p{L}\\p{N}]", "")
                .toUpperCase(Locale.ROOT);
    }

    /** True for STOP in any case, with or without punctuation. */
    static boolean isStop(String text) {
        return word(text).equals("STOP");
    }

    /** True for YES or Y in any case, with or without punctuation. */
    static boolean isYes(String text) {
        String w = word(text);
        return w.equals("YES") || w.equals("Y");
    }
}
