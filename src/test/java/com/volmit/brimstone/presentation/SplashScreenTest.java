package com.volmit.brimstone.presentation;

import net.md_5.bungee.api.ChatColor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

final class SplashScreenTest {
    private static final SplashScreen.Details DETAILS = new SplashScreen.Details(
            "2.0.0", "Paper 26.1.2-74", "26.1-26.3", 25, "2026-11-05");

    @Test
    void rendersTheFiveDetailRowsBesideTheStandardArt() {
        List<String> lines = plainLines(SplashScreen.render(SplashArt.STANDARD, DETAILS));

        assertThat(lines).hasSize(6);
        assertThat(lines.get(0)).isEqualTo("██████╗ ██████╗ ██╗███╗   ███╗");
        assertThat(lines.get(1)).isEqualTo("██╔══██╗██╔══██╗██║████╗ ████║   Brimstone, Launchable TNT with effects");
        assertThat(lines.get(2)).endsWith("   Version: 2.0.0");
        assertThat(lines.get(3)).endsWith("   By: VolmitSoftware (Arcane Arts) | VolmitSoftware.com");
        assertThat(lines.get(4)).endsWith("   Server: Paper 26.1.2-74 | MC Support: 26.1-26.3");
        assertThat(lines.get(5)).endsWith("   Java: 25 | Date: 2026-11-05");
    }

    @Test
    void everyAlternateKeepsTheSameDetailRows() {
        List<String> expected = plainLines(SplashScreen.render(SplashArt.STANDARD, DETAILS));
        assertThat(SplashArt.ALTERNATES).hasSizeBetween(3, 5);
        for (SplashArt art : SplashArt.ALTERNATES) {
            List<String> lines = plainLines(SplashScreen.render(art, DETAILS));
            assertThat(art.rows().size()).as(art.name()).isLessThanOrEqualTo(SplashArt.HEIGHT);
            for (int row = 1; row < SplashArt.HEIGHT; row++) {
                String detail = expected.get(row).substring(SplashArt.STANDARD.width() + 3);
                assertThat(lines.get(row)).as(art.name()).endsWith("   " + detail);
            }
            for (String row : art.rows()) {
                for (char glyph : row.toCharArray()) {
                    assertThat(glyph == '█' || (glyph >= 0x2500 && glyph <= 0x257F) || (glyph >= 0x20 && glyph < 0x7F))
                            .as(art.name() + " uses a console-safe glyph " + glyph).isTrue();
                }
            }
            assertThat(art.caption().length()).isLessThanOrEqualTo(48);
        }
    }

    @Test
    void colorsFillWithTheDarkerToneAndEdgesWithTheLighterTone() {
        String rendered = SplashScreen.render(SplashArt.STANDARD, DETAILS);

        assertThat(rendered).startsWith("\n");
        assertThat(rendered).contains(ChatColor.of(BrimstoneTheme.RIGHT) + "█");
        assertThat(rendered).contains(ChatColor.of(BrimstoneTheme.LEFT) + "╗");
        assertThat(rendered).contains(ChatColor.of(BrimstoneTheme.ACCENT) + "2.0.0");
        assertThat(rendered).contains(ChatColor.of(BrimstoneTheme.META) + "Version: ");
    }

    @Test
    void alternatesAppearOnlyWhenAllowedAndRarely() {
        Random random = new Random(7L);
        int alternates = 0;
        for (int start = 0; start < 10_000; start++) {
            if (SplashScreen.choose(true, random) != SplashArt.STANDARD) {
                alternates++;
            }
            assertThat(SplashScreen.choose(false, random)).isSameAs(SplashArt.STANDARD);
        }
        assertThat(alternates).isBetween(800, 1200);
    }

    private static List<String> plainLines(String rendered) {
        String[] split = ChatColor.stripColor(rendered).split("\n");
        List<String> lines = new ArrayList<>(split.length);
        for (int index = 1; index < split.length; index++) {
            lines.add(split[index]);
        }
        return lines;
    }
}
