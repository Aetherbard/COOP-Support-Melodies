package dev.hytalemodding.config;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

/**
 * Every tunable value in the mod. The server saves this as COOP-Support-Melodies.json in the mod's data folder.
 *
 * Each nested class below is one section of that file, and the values assigned to the fields are the defaults.
 * To add a buff, add a section class for it, and add it to CODEC and copyFrom() below.
 * Changes to the file apply after a server restart.
 */
public class CoopSupportMelodiesConfig {

    /** The mod version that wrote this server's file. The mod sets this itself. See SettingsUpdater. */
    public String modVersion = "";

    // Always read a section through this object rather than keeping it, because /changeconfig swaps sections.
    // "volatile" makes every world see a swap straight away, since each world runs on its own thread.
    public volatile Detection detection = new Detection();
    public volatile Aura aura = new Aura();
    public volatile SpeedBuff speedBuff = new SpeedBuff();
    public volatile MiningBuff miningBuff = new MiningBuff();
    public volatile AttackBuff attackBuff = new AttackBuff();
    public volatile Messages messages = new Messages();
    public volatile Songs songs = new Songs();

    /** Puts every setting back to its default. */
    public void resetToDefaults() {
        copyFrom(new CoopSupportMelodiesConfig());
    }

    /** Takes every setting from another config. The rest of the mod keeps using this same object. */
    public void copyFrom(CoopSupportMelodiesConfig other) {
        detection = other.detection;
        aura = other.aura;
        speedBuff = other.speedBuff;
        miningBuff = other.miningBuff;
        attackBuff = other.attackBuff;
        messages = other.messages;
        songs = other.songs;
    }

    /** How we notice that someone is playing. */
    public static class Detection {
        /** How often, in seconds, we check whether each player is playing. */
        public double checkIntervalSeconds = 0.25;

        /** How long, in milliseconds, a song can go without advancing before we count it as stopped. */
        public long songTimeoutMs = 500L;

        static final BuilderCodec<Detection> CODEC = BuilderCodec.builder(Detection.class, Detection::new)
            .append(new KeyedCodec<>("CheckIntervalSeconds", Codec.DOUBLE),
                (section, value) -> section.checkIntervalSeconds = value, section -> section.checkIntervalSeconds).add()
            .append(new KeyedCodec<>("SongTimeoutMs", Codec.LONG),
                (section, value) -> section.songTimeoutMs = value, section -> section.songTimeoutMs).add()
            .build();
    }

    /** Settings shared by every buff. */
    public static class Aura {
        /** How far, in blocks, the aura reaches from the musician. */
        public double radiusBlocks = 10.0;

        /** How often, in seconds, buffs are refreshed. Keep every buff's DurationSeconds longer than this. */
        public double refreshIntervalSeconds = 1.0;

        /** Whether musicians receive their own buffs. */
        public boolean affectsMusician = true;

        static final BuilderCodec<Aura> CODEC = BuilderCodec.builder(Aura.class, Aura::new)
            .append(new KeyedCodec<>("RadiusBlocks", Codec.DOUBLE),
                (section, value) -> section.radiusBlocks = value, section -> section.radiusBlocks).add()
            .append(new KeyedCodec<>("RefreshIntervalSeconds", Codec.DOUBLE),
                (section, value) -> section.refreshIntervalSeconds = value, section -> section.refreshIntervalSeconds).add()
            .append(new KeyedCodec<>("AffectsMusician", Codec.BOOLEAN),
                (section, value) -> section.affectsMusician = value, section -> section.affectsMusician).add()
            .build();
    }

    public static class SpeedBuff {
        /** How long, in seconds, the buff lasts after the music stops or the player leaves the aura. */
        public double durationSeconds = 2.0;

        /** Movement speed while buffed. 2.0 means twice as fast. */
        public double speedMultiplier = 2.0;

        static final BuilderCodec<SpeedBuff> CODEC = BuilderCodec.builder(SpeedBuff.class, SpeedBuff::new)
            .append(new KeyedCodec<>("DurationSeconds", Codec.DOUBLE),
                (section, value) -> section.durationSeconds = value, section -> section.durationSeconds).add()
            .append(new KeyedCodec<>("SpeedMultiplier", Codec.DOUBLE),
                (section, value) -> section.speedMultiplier = value, section -> section.speedMultiplier).add()
            .build();
    }

    public static class MiningBuff {
        /** How long, in seconds, the buff lasts after the music stops or the player leaves the aura. */
        public double durationSeconds = 2.0;

        /** Damage per hit on a block while buffed. 1.5 means 50% more. */
        public double blockDamageMultiplier = 1.5;

        static final BuilderCodec<MiningBuff> CODEC = BuilderCodec.builder(MiningBuff.class, MiningBuff::new)
            .append(new KeyedCodec<>("DurationSeconds", Codec.DOUBLE),
                (section, value) -> section.durationSeconds = value, section -> section.durationSeconds).add()
            .append(new KeyedCodec<>("BlockDamageMultiplier", Codec.DOUBLE),
                (section, value) -> section.blockDamageMultiplier = value, section -> section.blockDamageMultiplier).add()
            .build();
    }

    public static class AttackBuff {
        /** How long, in seconds, the buff lasts after the music stops or the player leaves the aura. */
        public double durationSeconds = 30.0;

        /** Damage dealt while buffed. 1.5 means 50% more. */
        public double damageMultiplier = 1.5;

        static final BuilderCodec<AttackBuff> CODEC = BuilderCodec.builder(AttackBuff.class, AttackBuff::new)
            .append(new KeyedCodec<>("DurationSeconds", Codec.DOUBLE),
                (section, value) -> section.durationSeconds = value, section -> section.durationSeconds).add()
            .append(new KeyedCodec<>("DamageMultiplier", Codec.DOUBLE),
                (section, value) -> section.damageMultiplier = value, section -> section.damageMultiplier).add()
            .build();
    }

    /** Chat and console messages that help with testing. */
    public static class Messages {
        /** Tells players when we detect that they started or stopped playing. */
        public boolean showStartAndStop = true;

        /** Reports who gained a buff, in the musician's chat and the server console. */
        public boolean showBuffGained = true;

        static final BuilderCodec<Messages> CODEC = BuilderCodec.builder(Messages.class, Messages::new)
            .append(new KeyedCodec<>("ShowStartAndStop", Codec.BOOLEAN),
                (section, value) -> section.showStartAndStop = value, section -> section.showStartAndStop).add()
            .append(new KeyedCodec<>("ShowBuffGained", Codec.BOOLEAN),
                (section, value) -> section.showBuffGained = value, section -> section.showBuffGained).add()
            .build();
    }

    /** Rules for songs that players upload. */
    public static class Songs {
        /** The largest MIDI file a player can upload, in bytes. Playing a very big song slows down the server. */
        public long maxUploadBytes = 500_000L;

        static final BuilderCodec<Songs> CODEC = BuilderCodec.builder(Songs.class, Songs::new)
            .append(new KeyedCodec<>("MaxUploadBytes", Codec.LONG),
                (section, value) -> section.maxUploadBytes = value, section -> section.maxUploadBytes).add()
            .build();
    }

    // A codec tells Hytale how to turn an object into JSON and back. This one joins the sections into one file,
    // in this order.
    public static final BuilderCodec<CoopSupportMelodiesConfig> CODEC =
        BuilderCodec.builder(CoopSupportMelodiesConfig.class, CoopSupportMelodiesConfig::new)
            .append(new KeyedCodec<>("ModVersion", Codec.STRING),
                (config, value) -> config.modVersion = value, config -> config.modVersion).add()
            .append(new KeyedCodec<>("Detection", Detection.CODEC),
                (config, value) -> config.detection = value, config -> config.detection).add()
            .append(new KeyedCodec<>("Aura", Aura.CODEC),
                (config, value) -> config.aura = value, config -> config.aura).add()
            .append(new KeyedCodec<>("SpeedBuff", SpeedBuff.CODEC),
                (config, value) -> config.speedBuff = value, config -> config.speedBuff).add()
            .append(new KeyedCodec<>("MiningBuff", MiningBuff.CODEC),
                (config, value) -> config.miningBuff = value, config -> config.miningBuff).add()
            .append(new KeyedCodec<>("AttackBuff", AttackBuff.CODEC),
                (config, value) -> config.attackBuff = value, config -> config.attackBuff).add()
            .append(new KeyedCodec<>("Messages", Messages.CODEC),
                (config, value) -> config.messages = value, config -> config.messages).add()
            .append(new KeyedCodec<>("Songs", Songs.CODEC),
                (config, value) -> config.songs = value, config -> config.songs).add()
            .build();
}
