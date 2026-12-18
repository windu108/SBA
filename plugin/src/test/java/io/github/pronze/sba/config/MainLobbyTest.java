package io.github.pronze.sba.config;

import io.github.pronze.sba.visuals.MainLobbyVisualsManager;
import org.bukkit.entity.Player;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.*;

public class MainLobbyTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void removalClearsOnlyTheMainLobbyLocationAndPersists() throws Exception {
        Files.writeString(folder.newFile("sbaconfig.yml").toPath(), """
                main-lobby:
                  enabled: true
                  world: hub
                  x: 1
                  y: 65
                  z: 2
                  yaw: 90
                  pitch: 45
                  custom-chat: false
                  tablist-modifications: true
                  progress-format: custom
                lobby-scoreboard:
                  enabled: true
                """);
        var config = new SBAConfig(null) {
            @Override public void loadDefaults() {}
        };
        config.dataFolder = folder.getRoot();
        config.forceReload();
        assertTrue(config.getBoolean("main-lobby.enabled", false));
        for (int i = 0; i < 2; i++) {
            config.removeLobby();
            assertCleared(config);
            config.forceReload();
            assertCleared(config);
        }
    }

    private static void assertCleared(SBAConfig config) {
        assertFalse(config.getBoolean("main-lobby.enabled", true));
        var remaining = config.getSubKeys("main-lobby");
        for (var key : List.of("world", "x", "y", "z", "yaw", "pitch")) {
            assertFalse(key, remaining.contains(key));
        }
        assertFalse(config.getBoolean("main-lobby.custom-chat", true));
        assertTrue(config.getBoolean("main-lobby.tablist-modifications", false));
        assertEquals("custom", config.getString("main-lobby.progress-format"));
        assertTrue(config.getBoolean("lobby-scoreboard.enabled", false));
    }

    @Test
    public void disablingDoesNotClearAnotherScoreboardOrTabList() {
        var player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class[]{Player.class},
                (self, method, args) -> {
                    if (method.getName().equals("hashCode")) return System.identityHashCode(self);
                    throw new AssertionError(method);
                });
        var lobby = new MainLobbyVisualsManager();
        lobby.disable();
        lobby.remove(player);
        lobby.create(player);
    }
}
