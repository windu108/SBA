package io.github.pronze.sba.lib.lang;

import io.github.pronze.sba.lang.Message;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class LanguageServiceTest {
    @Test
    public void oldMergedEnglishSplitsAtTheResultsHeadingAndRendersAllPlaceholders() throws Exception {
        var resource = getClass().getResourceAsStream("/languages/language_en.yml");
        assertNotNull(resource);
        var language = YamlConfiguration.loadConfiguration(new InputStreamReader(resource, StandardCharsets.UTF_8));
        var start = language.getStringList("game-start.message");
        var end = language.getStringList("overstats.message");
        assertTrue(start.stream().anyMatch(line -> line.contains("Protect your bed")));
        assertFalse(start.toString().contains("%"));
        assertEquals(-1, LanguageService.resultsStart(start));
        var merged = new ArrayList<>(start);
        merged.addAll(end);
        assertEquals(start.size(), LanguageService.resultsStart(merged));

        // Tests run with SBA's relocated Adventure backend, as packaged for the server.
        var api = Class.forName("sba.sl.impl.spectator.Spectator");
        var backend = Class.forName("sba.sl.impl.adventure.spectator.AdventureBackend");
        api.getMethod("setBackend", Class.forName("sba.sl.impl.spectator.SpectatorBackend"))
                .invoke(null, backend.getConstructor().newInstance());
        var message = Message.of(end).replace("%color%", "§a").replace("%win_team%", "Green")
                .replace("%winners%", "Windu108");
        for (var rank : List.of("first", "second", "third")) {
            message.replace("%" + rank + "_killer_name%", rank + " player")
                    .replace("%" + rank + "_killer_score%", "5");
        }
        var rendered = String.join("\n", message.toStringList());
        assertFalse(rendered.contains("%"));
        for (var token : List.of("Green", "Windu108", "first player", "second player", "third player", "5")) {
            assertTrue(rendered.contains(token));
        }
    }
}
