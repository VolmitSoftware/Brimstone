package com.volmit.brimstone.localization;

import art.arcane.volmlib.util.localization.MessageKey;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BundledLanguageResourcesTest {
    private static final Pattern VARIABLE = Pattern.compile("^ {2}\\{([A-Za-z0-9_]+)} {2}\\S");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([A-Za-z0-9_]+)}");

    @Test
    void everyPlaceholderInTheCatalogIsInTheHeaderDictionary() {
        Set<String> dictionary = dictionary(LanguageService.header("en_US"));
        Set<String> missing = new TreeSet<>();
        for (MessageKey key : BrimstoneMessages.catalog().keys()) {
            Matcher matcher = PLACEHOLDER.matcher(key.englishValue().toString());
            while (matcher.find()) {
                if (!dictionary.contains(matcher.group(1))) {
                    missing.add(matcher.group(1) + " in " + key.id());
                }
            }
        }
        assertEquals(Set.of(), missing);
    }

    @Test
    void everySourceCatalogStartsWithTheFourSectionHeader() throws IOException {
        Path languages = Path.of("src/main/resources/languages");
        List<Path> catalogs;
        try (Stream<Path> files = Files.list(languages)) {
            catalogs = files.filter(path -> path.toString().endsWith(".toml")).sorted().toList();
        }
        assertEquals(17, catalogs.size());
        for (Path catalog : catalogs) {
            String locale = catalog.getFileName().toString().replace(".toml", "");
            List<String> expected = LanguageService.header(locale);
            List<String> lines = Files.readAllLines(catalog, StandardCharsets.UTF_8);
            for (int index = 0; index < expected.size(); index++) {
                String line = expected.get(index);
                assertEquals(line.isEmpty() ? "#" : "# " + line, lines.get(index), locale + " header line " + (index + 1));
            }
            long sections = lines.stream().limit(expected.size()).filter(line -> line.startsWith("# === ")).count();
            assertEquals(4, sections, locale);
            assertTrue(lines.contains("[command.feedback]"), locale);
        }
    }

    private static Set<String> dictionary(List<String> header) {
        Set<String> names = new HashSet<>();
        for (String line : header) {
            Matcher matcher = VARIABLE.matcher(line);
            if (matcher.find()) {
                names.add(matcher.group(1));
            }
        }
        return names;
    }
}
