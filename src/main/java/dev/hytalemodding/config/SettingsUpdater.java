package dev.hytalemodding.config;

import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.util.Config;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;

/**
 * Replaces the settings file with the new defaults whenever the mod's version changes.
 *
 * Without this, servers would keep the numbers from the version they first installed,
 * because the file lists every value and the file wins over the defaults in the code.
 */
public final class SettingsUpdater {

    private SettingsUpdater() {
    }

    /** Resets the settings if another mod version wrote them, then saves the file. Call once, before using them. */
    public static void updateAndSave(@Nonnull Config<CoopSupportMelodiesConfig> config, @Nonnull Path folder,
                                     @Nonnull String fileName, @Nonnull String modVersion,
                                     @Nonnull HytaleLogger logger) {
        CoopSupportMelodiesConfig settings = config.get();

        if (!modVersion.equals(settings.modVersion)) {
            Path file = folder.resolve(fileName + ".json");
            // On a first install there is no file yet, so there is nothing to back up.
            if (Files.exists(file)) {
                backUp(file, folder.resolve(fileName + ".old.json"), logger);
                logger.at(Level.INFO).log("Settings reset to the defaults of version %s", modVersion);
            }
            settings.resetToDefaults();
            settings.modVersion = modVersion;
        }
        config.save();
    }

    /** Keeps the previous settings, in case numbers being tested were not copied into the code yet. */
    private static void backUp(@Nonnull Path file, @Nonnull Path backup, @Nonnull HytaleLogger logger) {
        try {
            Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.at(Level.WARNING).withCause(e).log("Could not back up the old settings");
        }
    }
}
