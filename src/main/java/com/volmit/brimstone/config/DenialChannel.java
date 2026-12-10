package com.volmit.brimstone.config;

import java.util.Locale;

public enum DenialChannel {
    ACTION_BAR, CHAT, OFF;

    public static DenialChannel parse(String value) {
        if (value == null) {
            throw new IllegalArgumentException("presentation.denialChannel must be ACTION_BAR, CHAT, or OFF");
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("presentation.denialChannel must be ACTION_BAR, CHAT, or OFF", exception);
        }
    }
}
