package com.volmit.brimstone.presentation;

import art.arcane.volmlib.util.director.help.DirectorMiniMenu;
import art.arcane.volmlib.util.director.theme.DirectorThemes;
import art.arcane.volmlib.util.plugin.ComponentText;

public final class BrimstoneTheme {
    public static final String LEFT = DirectorThemes.BRIMSTONE.getPrimaryHex();
    public static final String RIGHT = DirectorThemes.BRIMSTONE.getSecondaryHex();
    public static final String ACCENT = DirectorThemes.BRIMSTONE.getAccentHex();
    public static final String META = "#d98c84";

    private static final DirectorMiniMenu.Theme THEME = new DirectorMiniMenu.Theme(LEFT, RIGHT, "#5c1a1a", RIGHT,
            ACCENT, LEFT, ACCENT, "#c7bcb5");

    private BrimstoneTheme() {
    }

    public static DirectorMiniMenu.Theme theme() {
        return THEME;
    }

    public static ComponentText entry(ComponentText content) {
        return ComponentText.markup("<" + THEME.muted() + ">⇀</" + THEME.muted() + "> ").append(content);
    }
}
