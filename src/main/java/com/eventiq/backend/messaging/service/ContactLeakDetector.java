package com.eventiq.backend.messaging.service;

import java.util.regex.Pattern;

/**
 * Section 6: "run outgoing message content through a lightweight detector
 * (regex for phone number patterns, email patterns, common 'call me on...'
 * phrasing) and block/flag messages that attempt to leak contact info
 * pre-unlock." Deliberately simple — this is a first line of defense
 * against casual attempts to route around the unlock paywall, not a
 * bulletproof filter. Sufficiently determined evasion (spelling numbers
 * out, splitting digits across messages) isn't something a regex catches
 * either way, and isn't the goal here.
 */
final class ContactLeakDetector {

    private static final Pattern PHONE_PATTERN = Pattern.compile("(\\+?\\d[\\d\\-.\\s]{6,}\\d)");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
    private static final Pattern SOLICITATION_PHRASE_PATTERN = Pattern.compile(
            "(?i)\\b(call me|whatsapp|reach me (at|on)|my number is|text me|contact me (at|on))\\b");

    private ContactLeakDetector() {
    }

    static boolean containsLikelyContactInfo(String content) {
        if (content == null) {
            return false;
        }
        return PHONE_PATTERN.matcher(content).find()
                || EMAIL_PATTERN.matcher(content).find()
                || SOLICITATION_PHRASE_PATTERN.matcher(content).find();
    }
}
