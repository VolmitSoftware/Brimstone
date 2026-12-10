package com.volmit.brimstone.presentation;

import art.arcane.volmlib.util.plugin.ComponentLog;
import art.arcane.volmlib.util.plugin.SplashScreenSupport;
import net.md_5.bungee.api.ChatColor;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Random;
import java.util.logging.Level;

public final class SplashScreen {
    private static final int ALTERNATE_CHANCE = 10;
    private static final String TAGLINE = "Launchable TNT with effects";
    private static final ChatColor FILL = ChatColor.of(BrimstoneTheme.RIGHT);
    private static final ChatColor EDGE = ChatColor.of(BrimstoneTheme.LEFT);
    private static final ChatColor META = ChatColor.of(BrimstoneTheme.META);
    private static final ChatColor VALUE = ChatColor.of(BrimstoneTheme.ACCENT);

    private SplashScreen() {
    }

    public static void print(Plugin plugin, String minecraftRange, boolean alternatesAllowed, boolean failure) {
        try {
            Details details = new Details(
                    plugin.getDescription().getVersion(),
                    SplashScreenSupport.serverVersionWithoutMcSuffix(plugin.getServer().getVersion()),
                    minecraftRange,
                    SplashScreenSupport.javaMajorVersion(),
                    SplashScreenSupport.startupDate()
            );
            SplashArt art = failure ? SplashArt.STANDARD : choose(alternatesAllowed, new Random());
            ComponentLog.logLegacy(plugin, plugin.getLogger(), "", Level.INFO, render(art, details), null);
        } catch (RuntimeException | LinkageError exception) {
            plugin.getLogger().log(Level.WARNING, "The Brimstone startup banner could not be rendered", exception);
        }
    }

    static SplashArt choose(boolean alternatesAllowed, Random random) {
        if (!alternatesAllowed || random.nextInt(ALTERNATE_CHANCE) != 0) {
            return SplashArt.STANDARD;
        }
        return SplashArt.ALTERNATES.get(random.nextInt(SplashArt.ALTERNATES.size()));
    }

    static List<String> detailRows(Details details) {
        String separator = META + " | ";
        return List.of(
                "",
                VALUE + "Brimstone" + META + ", " + TAGLINE,
                META + "Version: " + VALUE + details.version(),
                META + "By: " + VALUE + "VolmitSoftware (Arcane Arts)" + separator + VALUE + "VolmitSoftware.com",
                META + "Server: " + VALUE + details.server() + separator + META + "MC Support: " + VALUE + details.minecraftRange(),
                META + "Java: " + VALUE + details.javaVersion() + separator + META + "Date: " + VALUE + details.date()
        );
    }

    static String render(SplashArt art, Details details) {
        List<String> rows = detailRows(details);
        int width = art.width();
        StringBuilder output = new StringBuilder(1024).append('\n');
        for (int row = 0; row < SplashArt.HEIGHT; row++) {
            String artRow = row < art.rows().size() ? art.rows().get(row) : "";
            appendArt(output, artRow);
            String detail = rows.get(row);
            if (!detail.isEmpty()) {
                output.append(" ".repeat(width - artRow.length() + 3)).append(detail);
            }
            output.append(ChatColor.RESET).append('\n');
        }
        if (!art.caption().isEmpty()) {
            output.append(VALUE).append(art.caption()).append(ChatColor.RESET).append('\n');
        }
        return output.toString();
    }

    private static void appendArt(StringBuilder output, String row) {
        ChatColor previous = null;
        for (int index = 0; index < row.length(); index++) {
            char glyph = row.charAt(index);
            if (glyph != ' ') {
                ChatColor color = glyph == '█' ? FILL : EDGE;
                if (color != previous) {
                    output.append(color);
                    previous = color;
                }
            }
            output.append(glyph);
        }
    }

    record Details(String version, String server, String minecraftRange, int javaVersion, String date) {
    }
}
