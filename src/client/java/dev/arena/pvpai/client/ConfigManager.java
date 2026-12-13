package dev.arena.pvpai.client;

import dev.arena.pvpai.config.Json;
import dev.arena.pvpai.config.KitRegistry;
import dev.arena.pvpai.config.PvpConfig;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Loads and saves {@code config/pvpai.json}. Loading never throws: a corrupt file is backed up and
 * replaced with defaults, because a mod that crashes on a bad config is worse than one that resets.
 */
public final class ConfigManager {

    private static PvpConfig config = new PvpConfig();
    private static Path path;
    private static String lastError = "";

    private ConfigManager() {}

    public static void load() {
        FabricLoader loader = FabricLoader.getInstance();
        path = loader.getConfigDir().resolve("pvpai.json");
        if (!Files.isRegularFile(path)) {
            config = defaults();
            save();
            return;
        }
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            PvpConfig loaded = PvpConfig.fromJson(text);
            if (loaded.kit.profiles == null || loaded.kit.profiles.isEmpty()) {
                loaded.kit.profiles = KitRegistry.all();
            }
            config = loaded;
            config.general.running = false;
            config.learning.recordDemonstrations = false;
            lastError = "";
        } catch (Exception e) {
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            backupBadConfig();
            config = defaults();
            save();
        }
    }

    public static PvpConfig get() { return config; }

    public static void save() {
        if (path == null) return;
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, Json.write(config), StandardCharsets.UTF_8);
            lastError = "";
        } catch (IOException e) {
            lastError = "Could not save config: " + e.getMessage();
        }
    }

    private static void backupBadConfig() {
        try {
            if (Files.exists(path)) {
                Files.move(path, path.resolveSibling("pvpai.json.broken"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) { }
    }

    private static PvpConfig defaults() {
        PvpConfig c = new PvpConfig();
        c.kit.profiles = KitRegistry.all();
        c.kit.active = "vanilla_sword";
        return c;
    }

    public static Path path() { return path; }
    public static String lastError() { return lastError; }
}
