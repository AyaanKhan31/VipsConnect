package com.vips.vipsconnect.controllers;

/** Small checks for text that comes from the app. */
final class Texts {

    private Texts() {
    }

    static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    static boolean isLongerThan(String text, int max) {
        return text != null && text.trim().length() > max;
    }

    /** Turns an empty box into null, so the database stays tidy. */
    static String clean(String text) {
        return isBlank(text) ? null : text.trim();
    }

    /** Only normal web links, so a saved link can never run anything on a phone. */
    static boolean isWebLink(String text) {
        if (isBlank(text) || isLongerThan(text, 250)) {
            return false;
        }
        String link = text.trim().toLowerCase(java.util.Locale.ROOT);
        return (link.startsWith("https://") || link.startsWith("http://")) && !link.contains(" ");
    }
}
