package dev.hytalemodding.instrument;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.song.Song;
import net.conczin.data.MelodyAsset;
import net.conczin.data.MelodyProgress;
import net.conczin.data.MelodySyncRegistry;
import net.conczin.data.YmmersiveMelodiesRegistry;
import net.conczin.utils.Utils;

import javax.annotation.Nonnull;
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

    /** The ID of the song on the held instrument, or "" if there is none. */
    @Nonnull
    public static String current(@Nonnull Ref<EntityStore> player) {
        return isHoldingInstrument(player)
            ? Utils.getData(player, InstrumentListener.PROGRESS_KEY, MelodyProgress.CODEC).melody
            : "";
    }

    /** Starts a song from the beginning. Returns false if the player isn't holding an instrument. */
    public static boolean play(@Nonnull Ref<EntityStore> player, @Nonnull Song song) {
        return setSong(player, song.id());
    }

    /** Stops the music. Returns false if the player isn't holding an instrument. */
    public static boolean stop(@Nonnull Ref<EntityStore> player) {
        return setSong(player, "");
    }

    private static boolean setSong(@Nonnull Ref<EntityStore> player, @Nonnull String songId) {
        // The item could change while the menu is open, and song data must not end up on, say, a sword.
        if (!isHoldingInstrument(player)) {
            return false;
        }
        // Ymmersive Melodies keeps nearby players in time with each other, so it must know we left the old song.
        String oldSong = current(player);
        if (!oldSong.isEmpty()) {
            MelodySyncRegistry.removePlayer(Utils.getUUID(player), oldSong);
        }
        // A new MelodyProgress has all its times at 0, which means "from the beginning".
        MelodyProgress progress = new MelodyProgress();
        progress.melody = songId;
        Utils.setData(player, InstrumentListener.PROGRESS_KEY, MelodyProgress.CODEC, progress);
        return true;
    }

    private static boolean isHoldingInstrument(@Nonnull Ref<EntityStore> player) {
        ItemStack item = InventoryComponent.getItemInHand(player.getStore(), player);
        return item != null && item.getItemId().startsWith(INSTRUMENT_ID_PREFIX);
    }
}
