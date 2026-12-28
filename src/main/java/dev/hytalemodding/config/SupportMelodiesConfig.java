package dev.hytalemodding.config;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

/**
 * All tunable numbers for the mod. The server saves this as SupportMelodies.json in the mod's data folder.
 * The values assigned to the fields below are the defaults. Changes to the file apply after a server restart.
 */
public class SupportMelodiesConfig {

    // The codec tells Hytale how to turn each field into a JSON entry and back again.
    public static final BuilderCodec<SupportMelodiesConfig> CODEC =
        BuilderCodec.builder(SupportMelodiesConfig.class, SupportMelodiesConfig::new)
            .append(
                new KeyedCodec<>("DetectionIntervalSeconds", Codec.FLOAT),
                (config, value) -> config.detectionIntervalSeconds = value,
                config -> config.detectionIntervalSeconds
            )
            .add()
            .append(
                new KeyedCodec<>("PlayingTimeoutMs", Codec.LONG),
                (config, value) -> config.playingTimeoutMs = value,
                config -> config.playingTimeoutMs
            )
            .add()
            .append(
                new KeyedCodec<>("ShowDetectionMessages", Codec.BOOLEAN),
                (config, value) -> config.showDetectionMessages = value,
                config -> config.showDetectionMessages
            )
            .add()
            .append(
                new KeyedCodec<>("AuraRadius", Codec.DOUBLE),
                (config, value) -> config.auraRadius = value,
                config -> config.auraRadius
            )
            .add()
            .append(
                new KeyedCodec<>("PulseIntervalSeconds", Codec.FLOAT),
                (config, value) -> config.pulseIntervalSeconds = value,
                config -> config.pulseIntervalSeconds
            )
            .add()
            .append(
                new KeyedCodec<>("BuffDurationSeconds", Codec.FLOAT),
                (config, value) -> config.buffDurationSeconds = value,
                config -> config.buffDurationSeconds
            )
            .add()
            .append(
                new KeyedCodec<>("BuffMusician", Codec.BOOLEAN),
                (config, value) -> config.buffMusician = value,
                config -> config.buffMusician
            )
            .add()
            .append(
                new KeyedCodec<>("ShowBuffMessages", Codec.BOOLEAN),
                (config, value) -> config.showBuffMessages = value,
                config -> config.showBuffMessages
            )
            .add()
            .build();

    /** How often, in seconds, we check whether each player is playing. */
    private float detectionIntervalSeconds = 0.25f;

    /** How long, in milliseconds, a song can go without advancing before we count it as stopped. */
    private long playingTimeoutMs = 500L;

    /** Sends the player a chat message on start and stop. Useful for testing. */
    private boolean showDetectionMessages = true;

    /** How far, in blocks, the aura reaches from the musician. */
    private double auraRadius = 10.0;

    /** How often, in seconds, a musician refreshes the buffs. */
    private float pulseIntervalSeconds = 1.0f;

    /**
     * How long, in seconds, a buff lasts after a pulse. Keep this longer than the pulse interval,
     * or the buff will blink off between pulses.
     */
    private float buffDurationSeconds = 2.0f;

    /** Whether musicians receive their own buffs. */
    private boolean buffMusician = true;

    /** Reports in chat and the server console when someone gains a buff. Useful for testing. */
    private boolean showBuffMessages = true;

    public boolean isShowBuffMessages() {
        return showBuffMessages;
    }

    public double getAuraRadius() {
        return auraRadius;
    }

    public float getPulseIntervalSeconds() {
        return pulseIntervalSeconds;
    }

    public float getBuffDurationSeconds() {
        return buffDurationSeconds;
    }

    public boolean isBuffMusician() {
        return buffMusician;
    }

    public float getDetectionIntervalSeconds() {
        return detectionIntervalSeconds;
    }

    public long getPlayingTimeoutMs() {
        return playingTimeoutMs;
    }

    public boolean isShowDetectionMessages() {
        return showDetectionMessages;
    }
}
