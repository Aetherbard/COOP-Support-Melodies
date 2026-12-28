package dev.hytalemodding;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.Config;
import dev.hytalemodding.aura.AuraManager;
import dev.hytalemodding.aura.BuffProfile;
import dev.hytalemodding.config.SupportMelodiesConfig;
import dev.hytalemodding.instrument.InstrumentListener;
import dev.hytalemodding.instrument.PlayingInstrument;

import javax.annotation.Nonnull;
import java.util.List;

/**
 * Entry point of the mod. It only wires the pieces together; the real work lives in the other classes.
 */
public class SupportMelodiesPlugin extends JavaPlugin {

    private final Config<SupportMelodiesConfig> config;

    public SupportMelodiesPlugin(@Nonnull JavaPluginInit init) {
        super(init);
        // Hytale requires configs to be declared here, before setup() runs.
        config = this.withConfig("SupportMelodies", SupportMelodiesConfig.CODEC);
    }

    @Override
    protected void setup() {
        // An error here stops the server from starting, with a clear message in the log.
        InstrumentListener.requireYmmersiveMelodies();

        // Writes the file with default values the first time, so there is something to edit.
        config.save();

        // Registered without a save codec, so this marker is never written to the player's save file.
        ComponentType<EntityStore, PlayingInstrument> playingType =
            this.getEntityStoreRegistry().registerComponent(PlayingInstrument.class, PlayingInstrument::new);

        // The one buff profile for now. Playlists will supply their own profiles later.
        BuffProfile defaultProfile = new BuffProfile(List.of("Support_Speed"));
        AuraManager auraManager = new AuraManager(config.get());

        this.getEntityStoreRegistry().registerSystem(
            new InstrumentListener(config.get(), playingType, auraManager, defaultProfile));
    }
}
