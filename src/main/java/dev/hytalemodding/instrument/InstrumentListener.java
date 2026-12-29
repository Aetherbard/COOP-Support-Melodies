package dev.hytalemodding.instrument;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Resource;
import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.time.TimeResource;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.aura.AuraManager;
import dev.hytalemodding.aura.BuffProfile;
import dev.hytalemodding.config.CoopSupportMelodiesConfig;
import net.conczin.data.MelodyProgress;

import javax.annotation.Nonnull;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Works out which players are playing an instrument, and pulses their aura while they do.
 * Only this package knows about Ymmersive Melodies, so if that mod changes, only these files should need fixing.
 *
 * Ymmersive Melodies has no "started" or "stopped" events, so we check every player on a short timer.
 */
public class InstrumentListener extends EntityTickingSystem<EntityStore> {

    /** The name Ymmersive Melodies uses to store song progress on the instrument item. */
    static final String PROGRESS_KEY = "MelodyProgress";

    private final CoopSupportMelodiesConfig config;
    private final ComponentType<EntityStore, PlayingInstrument> playingType;
    private final AuraManager auraManager;
    private final Supplier<BuffProfile> profile;

    /** Each world has its own timer. Hytale's ready-made timer can't change its interval while running. */
    private final ResourceType<EntityStore, CheckTimer> timerType =
        this.registerResource(CheckTimer.class, CheckTimer::new);

    /** @param profile asked for the current profile at every pulse, so changed durations apply straight away */
    public InstrumentListener(@Nonnull CoopSupportMelodiesConfig config,
                              @Nonnull ComponentType<EntityStore, PlayingInstrument> playingType,
                              @Nonnull AuraManager auraManager,
                              @Nonnull Supplier<BuffProfile> profile) {
        this.config = config;
        this.playingType = playingType;
        this.auraManager = auraManager;
        this.profile = profile;
    }

    /**
     * Checks at startup that we can reach Ymmersive Melodies' code.
     * Without this, a problem would stay hidden until a player joined, and would then crash the world.
     */
    public static void requireYmmersiveMelodies() {
        try {
            // Reading CODEC makes Java load the class now rather than when it is first needed.
            Objects.requireNonNull(MelodyProgress.CODEC);
        } catch (LinkageError e) {
            throw new IllegalStateException("COOP-Support-Melodies can't access Ymmersive Melodies' code. "
                + "Check that a compatible version is in the mods folder. "
                + "If you are developing this mod, start the server with runJarServer, not runServer.", e);
        }
    }

    /** Limits this system to entities with a PlayerRef, which means real players. */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return PlayerRef.getComponentType();
    }

    /** Hytale calls this many times a second. We only go on to check the players once the interval has passed. */
    @Override
    public void tick(float dt, int systemIndex, @Nonnull Store<EntityStore> store) {
        CheckTimer timer = store.getResource(timerType);
        timer.seconds += dt;
        if (timer.seconds >= config.detection.checkIntervalSeconds) {
            float elapsed = timer.seconds;
            timer.seconds = 0f;
            super.tick(elapsed, systemIndex, store);
        }
    }

    /** Called once per player for each check. */
    @Override
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        Ref<EntityStore> player = chunk.getReferenceTo(index);

        PlayingInstrument marker = chunk.getComponent(index, playingType);
        boolean wasPlaying = marker != null;
        boolean isPlaying = isPlaying(player, commandBuffer);
        if (wasPlaying && !isPlaying && !isSilentTooLong(marker, dt)) {
            return;
        }
        if (wasPlaying == isPlaying) {
            if (isPlaying) {
                marker.secondsSilent = -1f;
                marker.secondsSincePulse += dt;
                if (marker.secondsSincePulse >= config.aura.refreshIntervalSeconds) {
                    marker.secondsSincePulse = 0f;
                    auraManager.pulse(player, profile.get(), commandBuffer);
                }
            }
            return;
        }

        // Components can't be added or removed while Hytale is looping over players.
        // The command buffer queues the change and applies it safely afterwards.
        if (isPlaying) {
            commandBuffer.ensureComponent(player, playingType);
            // Pulse straight away so the buffs start with the music.
            auraManager.pulse(player, profile.get(), commandBuffer);
        } else {
            commandBuffer.tryRemoveComponent(player, playingType);
        }

        if (config.messages.showStartAndStop) {
            PlayerRef playerRef = chunk.getComponent(index, PlayerRef.getComponentType());
            playerRef.sendMessage(Message.raw(isPlaying
                ? "[COOP-Support-Melodies] Started playing"
                : "[COOP-Support-Melodies] Stopped playing"));
        }
    }

    /**
     * A playlist has a very short gap between two songs, and a check can land right in it. So the music only counts
     * as stopped after SongTimeoutMs of silence, and at least two checks.
     */
    private boolean isSilentTooLong(@Nonnull PlayingInstrument marker, float dt) {
        if (marker.secondsSilent < 0f) {
            marker.secondsSilent = 0f;
            return false;
        }
        marker.secondsSilent += dt;
        return marker.secondsSilent * 1000f >= config.detection.songTimeoutMs;
    }

    private boolean isPlaying(@Nonnull Ref<EntityStore> player, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        ItemStack heldItem = InventoryComponent.getItemInHand(commandBuffer, player);
        if (heldItem == null) {
            return false;
        }

        MelodyProgress progress = heldItem.getFromMetadataOrNull(PROGRESS_KEY, MelodyProgress.CODEC);
        // worldTime is 0 when a song has been picked but hasn't begun yet.
        if (progress == null || progress.melody.isEmpty() || progress.worldTime == 0L) {
            return false;
        }

        // A song name alone isn't enough: it stays on the item if the player switches away mid-song.
        // worldTime only moves while music plays, so it must also be recent.
        // A negative age means the time came from another world, so that isn't playing either.
        long now = commandBuffer.getResource(TimeResource.getResourceType()).getNow().toEpochMilli();
        long age = now - progress.worldTime;
        return age >= 0L && age <= config.detection.songTimeoutMs;
    }

    /** Seconds since the last check in one world. */
    private static class CheckTimer implements Resource<EntityStore> {
        private float seconds;

        @Nonnull
        @Override
        public Resource<EntityStore> clone() {
            CheckTimer copy = new CheckTimer();
            copy.seconds = seconds;
            return copy;
        }
    }
}
