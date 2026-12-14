package io.github.pronze.sba.lib.lang;
import io.github.pronze.sba.SBA;
import io.github.pronze.sba.lang.ILanguageService;
import io.github.pronze.sba.lang.Message;
import io.github.pronze.sba.utils.Logger;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.screamingsandals.lib.plugin.ServiceManager;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.serialize.SerializationException;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;
import io.github.pronze.sba.config.SBAConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Service
@Getter
public class LanguageService implements ILanguageService {
    private static final List<String> validLocale = List.of(
            "af", "ar", "ca", "cs", "da", "de", "el", "en", "es", "fi", "fr", "he", "hu",
            "it", "ja", "ko", "nl", "no", "pl", "pt", "pt-BR", "ro", "ru", "sr", "sv", "tr",
            "uk", "vi", "zh", "zh-cn"
    );

    public static LanguageService getInstance() {
        return ServiceManager.get(LanguageService.class);
    }

    public LanguageService(JavaPlugin plugin) {
        load(plugin);
    }

    public void load(JavaPlugin plugin) {
        locale = SBAConfig.getInstance().node("locale").getString("en");
        if (!validLocale.contains(locale.toLowerCase())) {
            Logger.warn("Invalid locale '{}' configured, falling back to 'en'", locale);
            locale = "en";
        }

        fallbackNode = loadBundledEnglishNode();

        try {
            var pathStr = plugin.getDataFolder().getAbsolutePath();
            pathStr = pathStr + "/languages/language_" + locale + ".yml";

            var loader = YamlConfigurationLoader
                    .builder()
                    .path(Paths.get(pathStr))
                    .nodeStyle(NodeStyle.BLOCK)
                    .build();
            configurationNode = loader.load();
            separateResults(configurationNode);
        } catch (Exception ex) {
            Bukkit.getLogger().warning("There was an error loading language file! Falling back to English.");
            configurationNode = fallbackNode;
        }

        if (configurationNode == null) {
            configurationNode = fallbackNode;
        }
    }

    // Earlier English files appended the whole results banner to game-start.message.
    // Split the loaded copy only, keeping any customized file on disk intact.
    static void separateResults(ConfigurationNode language) throws SerializationException {
        var start = language.node("game-start", "message");
        if (!start.isList()) return;
        var lines = start.getList(String.class, List.of());
        int split = resultsStart(lines);
        if (split < 0) return;
        var end = language.node("overstats", "message");
        if (end.virtual()) end.set(lines.subList(split, lines.size()));
        start.set(lines.subList(0, split));
    }

    static int resultsStart(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            if (line.contains("%win_team%") || line.contains("%winners%") || line.contains("%first_killer_")
                    || line.contains("%second_killer_") || line.contains("%third_killer_")) {
                // Keep the repeated heading with the results in the old bundled layout.
                if (i >= 4 && lines.get(i - 4).contains("■■■") && lines.get(i - 2).contains("Bed Wars")) {
                    return i - 4;
                }
                return i;
            }
        }
        return -1;
    }

    private ConfigurationNode loadBundledEnglishNode() {
        try {
            var fallbackLoader = YamlConfigurationLoader
                    .builder()
                    .buildAndLoadString(Objects.requireNonNull(readBundledEnglish(), "Bundled language file is missing"));
            return fallbackLoader;
        } catch (Exception ex) {
            Logger.error("Could not load bundled fallback language, creating empty fallback node.");
            return YamlConfigurationLoader
                    .builder()
                    .build()
                    .createNode();
        }
    }

    private String readBundledEnglish() throws Exception {
        try (InputStream input = LanguageService.class.getResourceAsStream("/languages/language_en.yml")) {
            if (input == null) {
                throw new Exception("Input is null while loading fallback language");
            }
            return new String(input.readAllBytes());
        }
    }

    @OnPostEnable
    public void postEnable() {
        if(SBA.isBroken())return;
        try {
            var fallbackFile = new File(SBA.getPluginInstance().getDataFolder() + "/languages", "language_fallback.yml");
            if (fallbackFile.exists()) {
                fallbackFile.delete();
            }

            fallbackFile.createNewFile();

            try (var input = LanguageService.class.getResourceAsStream("/languages/language_en.yml")) {
                if (input == null)
                        throw new Exception("Input is null while setting up fallback message");
                try (var output = new FileOutputStream(fallbackFile)) {
                    
                    input.transferTo(output);
                }
            }

            var loader = YamlConfigurationLoader
                    .builder()
                    .file(fallbackFile)
                    .nodeStyle(NodeStyle.BLOCK)
                    .build();

            fallbackNode = loader.load();
        } catch (Exception ex) {
            Bukkit.getLogger().warning("There was an error loading fallback language!");
            if (fallbackNode == null) {
                fallbackNode = loadBundledEnglishNode();
            }
        }

        if (configurationNode == null) {
            configurationNode = fallbackNode;
        }
    }

    private String locale;
    private ConfigurationNode configurationNode;
    private ConfigurationNode fallbackNode;

    @Override
    @NotNull
    public Message get(String... arguments) {
        return get(false, arguments);
    }

    public Message get(boolean fallback, String... arguments) {
        ConfigurationNode argumentNode = fallback ? fallbackNode.node((Object[]) arguments) :
                configurationNode.node((Object[]) arguments);

        try {
            if (argumentNode == null || argumentNode.empty()) {
                throw new UnsupportedOperationException("Could not find key for: " + Arrays.toString(arguments));
            }
            if (argumentNode.isList()) {
                return Message.of(argumentNode.getList(String.class));
            } else {
                return Message.of(List.of(Objects.requireNonNull(argumentNode.getString())));
            }
        } catch (SerializationException | UnsupportedOperationException e) {
            if (fallback) {
                Logger.error("Missing translation key for {}", Arrays.toString(arguments));
                //e.printStackTrace();
            }
        }

        if (!fallback)
            return get(true, arguments);
        return Message.of(List.of("TRANSLATION FOR: " + Arrays.toString(arguments) + " NOT FOUND!"));
    }
}
