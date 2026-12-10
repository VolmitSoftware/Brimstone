package com.volmit.brimstone.presentation;

import java.util.List;
import java.util.Objects;

public record SplashArt(String name, List<String> rows, String caption) {
    public static final int HEIGHT = 6;

    public static final SplashArt STANDARD = new SplashArt("standard", List.of(
            "██████╗ ██████╗ ██╗███╗   ███╗",
            "██╔══██╗██╔══██╗██║████╗ ████║",
            "██████╔╝██████╔╝██║██╔████╔██║",
            "██╔══██╗██╔══██╗██║██║╚██╔╝██║",
            "██████╔╝██║  ██║██║██║ ╚═╝ ██║",
            "╚═════╝ ╚═╝  ╚═╝╚═╝╚═╝     ╚═╝"
    ), "");

    public static final List<SplashArt> ALTERNATES = List.of(
            new SplashArt("crate", List.of(
                    "+---------+",
                    "|=========|",
                    "|   TNT   |",
                    "|=========|",
                    "+---------+"
            ), "Handle with care."),
            new SplashArt("fuse", List.of(
                    "      *   ",
                    "     /    ",
                    "  .-'-.   ",
                    " /     \\  ",
                    " \\     /  ",
                    "  '---'   "
            ), ""),
            new SplashArt("light", List.of(
                    "",
                    "╔╗ ╦═╗╦╔╦╗",
                    "╠╩╗╠╦╝║║║║",
                    "╚═╝╩╚═╩╩ ╩",
                    "",
                    ""
            ), ""),
            new SplashArt("blast", List.of(
                    " \\   |   / ",
                    "  \\  |  /  ",
                    "---- * ----",
                    "  /  |  \\  ",
                    " /   |   \\ "
            ), "Stand back.")
    );

    public SplashArt {
        Objects.requireNonNull(name, "name");
        rows = List.copyOf(rows);
        caption = Objects.requireNonNull(caption, "caption");
        if (rows.isEmpty() || rows.size() > HEIGHT) {
            throw new IllegalArgumentException("Splash art must have 1 to " + HEIGHT + " rows");
        }
    }

    public int width() {
        int width = 0;
        for (String row : rows) {
            width = Math.max(width, row.length());
        }
        return width;
    }
}
