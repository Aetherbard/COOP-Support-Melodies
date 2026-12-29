package dev.hytalemodding.instrument;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.time.TimeResource;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.song.Song;
import net.conczin.data.MelodyAsset;
import net.conczin.data.MelodyProgress;
import net.conczin.data.MelodySyncRegistry;
import net.conczin.data.YmmersiveMelodiesRegistry;
import net.conczin.utils.Utils;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * Lists the songs Ymmersive Melodies can play, and starts or stops one on the instrument a player is holding.
 *
 * Ymmersive Melodies keeps the current song as data on the item itself, and plays whatever song is written there.
 * So starting a song means writing its ID onto the item, and stopping means writing an empty one.
 */
public final class InstrumentSongs {

    /** All of Ymmersive Melodies' instruments have item IDs that start with this. */
    private static final String INSTRUMENT_ID_PREFIX = "Ymmersive_Melodies_";

    /** Our own mark on an instrument that is playing a playlist. */
    private static final String PLAYLIST_KEY = "CoopSupportMelodies_Playlist";

    private InstrumentSongs() {
    }

    /**
     * Everyone's uploads, then the built-in songs, each sorted by name.
     *
     * @param uploaderOf gives the uploader of a song in our own library, or null for any other song. We need it
     *                   because Ymmersive Melodies can't tell our uploads from its built-in songs
     */
    @Nonnull
    public static List<Song> list(@Nonnull Store<EntityStore> store, @Nonnull Function<String, UUID> uploaderOf) {
        List<Song> songs = new ArrayList<>();

        // Songs uploaded through Ymmersive Melodies' own menu, which only exist in this world.
        // They are stored per uploader. The uploader's ID is part of the song's ID, so anyone can play it.
        store.getResource(YmmersiveMelodiesRegistry.getResourceType()).getMelodies().forEach((uploader, uploads) ->
            uploads.keySet().forEach(name -> songs.add(new Song(uploader + ":" + name, name, uploader))));

        MelodyAsset.getAssetStore().getAssetMap().getAssetMap().values().forEach(asset ->
            songs.add(new Song(asset.getId(), asset.getMelody().name(), uploaderOf.apply(asset.getId()))));

        // false sorts before true, which puts uploads first.
        songs.sort(Comparator.comparing(Song::builtIn).thenComparing(Song::name, String.CASE_INSENSITIVE_ORDER));
        return songs;
    }

    /** Deletes a song that was uploaded through Ymmersive Melodies' own menu. Call it on the world's own thread. */
    public static void deleteOldUpload(@Nonnull Store<EntityStore> store, @Nonnull Song song) {
        YmmersiveMelodiesRegistry uploads = store.getResource(YmmersiveMelodiesRegistry.getResourceType());
        // Without this check, Ymmersive Melodies crashes on a player who has no uploads in this world.
        if (uploads.getMelodies().containsKey(song.uploader())) {
            uploads.delete(song.uploader(), song.name());
        }
    }

    /** Whether a song can be played in this world. */
    public static boolean exists(@Nonnull Store<EntityStore> store, @Nonnull String songId) {
        // Songs from Ymmersive Melodies' own upload menu have IDs like "<uploader>:<name>".
        String[] parts = songId.split(":", 2);
        return parts.length == 2
            ? store.getResource(YmmersiveMelodiesRegistry.getResourceType()).get(UUID.fromString(parts[0]), parts[1]) != null
            : MelodyAsset.getAssetStore().getAssetMap().getAsset(songId) != null;
    }

    /** The ID of the song on the held instrument, or "" if there is none. */
    @Nonnull
    public static String current(@Nonnull Ref<EntityStore> player) {
        ItemStack instrument = heldInstrument(player);
        return instrument == null ? "" : progressOf(instrument).melody;
    }

    /** Starts a song from the beginning and ends any playlist. Returns false if the player isn't holding an instrument. */
    public static boolean play(@Nonnull Ref<EntityStore> player, @Nonnull Song song) {
        return setSong(player, song.id(), null);
    }

    /** Stops the music and ends any playlist. Returns false if the player isn't holding an instrument. */
    public static boolean stop(@Nonnull Ref<EntityStore> player) {
        return setSong(player, "", null);
    }

    /**
     * Starts a song that is part of a playlist. Returns false if the player isn't holding an instrument.
     *
     * @param runId marks the instrument, so that needsNextSong recognises it
     */
    public static boolean playFromPlaylist(@Nonnull Ref<EntityStore> player, @Nonnull String songId, @Nonnull String runId) {
        return setSong(player, songId, runId);
    }

    /** Whether the player holds the instrument that this playlist plays on. */
    public static boolean hasPlaylist(@Nonnull Ref<EntityStore> player, @Nonnull String runId) {
        ItemStack instrument = heldInstrument(player);
        return instrument != null && isMarked(instrument, runId);
    }

    private static boolean isMarked(@Nonnull ItemStack instrument, @Nonnull String runId) {
        return runId.equals(instrument.getFromMetadataOrNull(PLAYLIST_KEY, Codec.STRING));
    }

    /** Whether the player holds the instrument that this playlist plays on, and its song has ended. */
    public static boolean needsNextSong(@Nonnull Ref<EntityStore> player, @Nonnull String runId) {
        ItemStack instrument = heldInstrument(player);
        if (instrument == null || !isMarked(instrument, runId)) {
            return false;
        }
        // Ymmersive Melodies empties the song when it ends. Our own Stop also removes the playlist's mark, so
        // an empty song with the mark still there always means that it ended by itself.
        MelodyProgress progress = progressOf(instrument);
        if (progress.melody.isEmpty() || !exists(player.getStore(), progress.melody)) {
            return true;
        }
        // Each world has its own clock. After moving to a world whose clock is behind, the song would stay silent.
        long now = player.getStore().getResource(TimeResource.getResourceType()).getNow().toEpochMilli();
        return progress.worldTime > now;
    }

    private static boolean setSong(@Nonnull Ref<EntityStore> player, @Nonnull String songId, @Nullable String runId) {
        // The item could change while the menu is open, and song data must not end up on, say, a sword.
        ItemStack instrument = heldInstrument(player);
        if (instrument == null) {
            return false;
        }
        // Ymmersive Melodies keeps nearby players in time with each other, so it must know we left the old song.
        String oldSong = progressOf(instrument).melody;
        if (!oldSong.isEmpty()) {
            MelodySyncRegistry.removePlayer(Utils.getUUID(player), oldSong);
        }
        // A new MelodyProgress has all its times at 0, which means "from the beginning".
        MelodyProgress progress = new MelodyProgress();
        progress.melody = songId;
        // Items can't be changed, only replaced by a changed copy. A null runId removes the playlist's mark.
        ItemStack changed = instrument
            .withMetadata(InstrumentListener.PROGRESS_KEY, MelodyProgress.CODEC, progress)
            .withMetadata(PLAYLIST_KEY, Codec.STRING, runId);
        InventoryComponent.Hotbar hotbar = player.getStore().getComponent(player, InventoryComponent.Hotbar.getComponentType());
        hotbar.getInventory().replaceItemStackInSlot(hotbar.getActiveSlot(), instrument, changed);
        return true;
    }

    public static boolean isHoldingInstrument(@Nonnull Ref<EntityStore> player) {
        return heldInstrument(player) != null;
    }

    /** The instrument in the player's selected hotbar slot, or null if there is something else or nothing in it. */
    @Nullable
    private static ItemStack heldInstrument(@Nonnull Ref<EntityStore> player) {
        InventoryComponent.Hotbar hotbar = player.getStore().getComponent(player, InventoryComponent.Hotbar.getComponentType());
        ItemStack item = hotbar == null ? null : hotbar.getActiveItem();
        // Hytale's builder tools use a slot of their own, so holding one of those doesn't count.
        boolean inHand = item != null && item == InventoryComponent.getItemInHand(player.getStore(), player);
        return inHand && item.getItemId().startsWith(INSTRUMENT_ID_PREFIX) ? item : null;
    }

    @Nonnull
    private static MelodyProgress progressOf(@Nonnull ItemStack instrument) {
        return instrument.getFromMetadataOrDefault(InstrumentListener.PROGRESS_KEY, MelodyProgress.CODEC);
    }
}
