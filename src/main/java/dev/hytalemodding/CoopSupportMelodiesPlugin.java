package dev.hytalemodding;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.core.util.Config;
import dev.hytalemodding.aura.AttackBuffSystem;
import dev.hytalemodding.aura.AuraManager;
import dev.hytalemodding.aura.BuffProfile;
import dev.hytalemodding.aura.MiningBuffSystem;
import dev.hytalemodding.aura.SpeedBuff;
import dev.hytalemodding.command.ChangeConfigCommand;
import dev.hytalemodding.command.PlaylistCommand;
import dev.hytalemodding.config.CoopSupportMelodiesConfig;
import dev.hytalemodding.config.SettingsUpdater;
import dev.hytalemodding.instrument.InstrumentListener;
import dev.hytalemodding.instrument.InstrumentMenu;
import dev.hytalemodding.instrument.PlayingInstrument;
import dev.hytalemodding.menu.MenuServices;
import dev.hytalemodding.menu.SongListPage;
import dev.hytalemodding.playlist.PlayerPlaylists;
import dev.hytalemodding.playlist.PlaylistPlayer;
import dev.hytalemodding.playlist.PlaylistRun;
import dev.hytalemodding.song.SongLibrary;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.logging.Level;

/**
 * Entry point of the mod. It only wires the pieces together; the real work lives in the other classes.
 */
public class CoopSupportMelodiesPlugin extends JavaPlugin {

    /** The settings file's name, without ".json". */
    private static final String CONFIG_NAME = "COOP-Support-Melodies";

    private final Config<CoopSupportMelodiesConfig> config;
    private SongLibrary songLibrary;

    public CoopSupportMelodiesPlugin(@Nonnull JavaPluginInit init) {
        super(init);
        // Hytale requires configs to be declared here, before setup() runs.
        config = this.withConfig(CONFIG_NAME, CoopSupportMelodiesConfig.CODEC);
    }

    @Override
    protected void setup() {
        // An error here stops the server from starting, with a clear message in the log.
        InstrumentListener.requireYmmersiveMelodies();

        // Also writes the file with default values the first time, so there is something to edit.
        SettingsUpdater.updateAndSave(config, this.getDataDirectory(), CONFIG_NAME,
            this.getManifest().getVersion().toString(), this.getLogger());

        CoopSupportMelodiesConfig settings = config.get();

        // Registered without a save codec, so this marker is never written to the player's save file.
        ComponentType<EntityStore, PlayingInstrument> playingType =
            this.getEntityStoreRegistry().registerComponent(PlayingInstrument.class, PlayingInstrument::new);

        AuraManager auraManager = new AuraManager(settings);

        this.getEntityStoreRegistry().registerSystem(new MiningBuffSystem(settings));
        this.getEntityStoreRegistry().registerSystem(new AttackBuffSystem(settings));
        this.getEntityStoreRegistry().registerSystem(
            new InstrumentListener(settings, playingType, auraManager, () -> defaultProfile(settings)));

        songLibrary = new SongLibrary(this.getDataDirectory(), this.getIdentifier().toString());

        // Registered with an ID and a codec, so unlike the marker above, this is written to the player's save file.
        ComponentType<EntityStore, PlayerPlaylists> playlistsType = this.getEntityStoreRegistry()
            .registerComponent(PlayerPlaylists.class, PlayerPlaylists.ID, PlayerPlaylists.CODEC);
        ComponentType<EntityStore, PlaylistRun> runType =
            this.getEntityStoreRegistry().registerComponent(PlaylistRun.class, PlaylistRun::new);
        PlaylistPlayer playlistPlayer = new PlaylistPlayer(playlistsType, runType);
        this.getEntityStoreRegistry().registerSystem(playlistPlayer);

        MenuServices menuServices = new MenuServices(songLibrary, playlistPlayer);
        InstrumentMenu.replaceRightClickPage(this, player -> new SongListPage(player, menuServices));

        this.getCommandRegistry().registerCommand(new ChangeConfigCommand(config, this::applySettings));
        this.getCommandRegistry().registerCommand(new PlaylistCommand(playlistsType, songLibrary, playlistPlayer));
    }

    /** The one buff profile for now. Playlists will supply their own profiles later. */
    private static BuffProfile defaultProfile(CoopSupportMelodiesConfig settings) {
        return new BuffProfile(List.of(
            new BuffProfile.Buff(SpeedBuff.EFFECT_ID, settings.speedBuff.durationSeconds),
            new BuffProfile.Buff(MiningBuffSystem.EFFECT_ID, settings.miningBuff.durationSeconds),
            new BuffProfile.Buff(AttackBuffSystem.EFFECT_ID, settings.attackBuff.durationSeconds)));
    }

    /** Runs after setup(), once Hytale has loaded every mod's assets. */
    @Override
    protected void start() {
        applySettings();
        songLibrary.loadAll();
    }

    /** Runs at startup and after every /changeconfig. Other values need no work: they are read when used. */
    private void applySettings() {
        CoopSupportMelodiesConfig settings = config.get();
        // Movement speed is the only strength Hytale applies itself, so Hytale has to be told when it changes.
        SpeedBuff.applyStrength(this.getIdentifier().toString(), settings.speedBuff.speedMultiplier);

        // Reads the speed back from Hytale, so this line proves which values are really in use.
        float speedInUse = EntityEffect.getAssetMap().getAsset(SpeedBuff.EFFECT_ID)
            .getApplicationEffects().getHorizontalSpeedMultiplier();
        this.getLogger().at(Level.INFO).log("Settings in use: radius %s, speed x%s for %ss, block damage x%s for %ss, attack damage x%s for %ss",
            settings.aura.radiusBlocks,
            speedInUse, settings.speedBuff.durationSeconds,
            settings.miningBuff.blockDamageMultiplier, settings.miningBuff.durationSeconds,
            settings.attackBuff.damageMultiplier, settings.attackBuff.durationSeconds);
    }
}
