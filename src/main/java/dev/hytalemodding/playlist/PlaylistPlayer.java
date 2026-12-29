package dev.hytalemodding.playlist;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.instrument.InstrumentSongs;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Plays playlists: it watches everyone who is playing one, and starts the next song when a song ends.
 *
 * Each playlist belongs to one instrument. While the player holds something else, it waits. Stopping the music or
 * picking a song in the menu frees the instrument from the playlist, so there is nothing more to watch.
 */
public class PlaylistPlayer extends EntityTickingSystem<EntityStore> {

    private final ComponentType<EntityStore, PlayerPlaylists> playlistsType;
    private final ComponentType<EntityStore, PlaylistRun> runType;

    public PlaylistPlayer(@Nonnull ComponentType<EntityStore, PlayerPlaylists> playlistsType,
                          @Nonnull ComponentType<EntityStore, PlaylistRun> runType) {
        this.playlistsType = playlistsType;
        this.runType = runType;
    }

    /** The player's playlists, only to look at. Unlike playlistsOf, this is always safe to call. */
    @Nonnull
    public List<Playlist> readPlaylists(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> player) {
        PlayerPlaylists playlists = store.getComponent(player, playlistsType);
        return playlists == null ? List.of() : playlists.all();
    }

    /**
     * The player's saved playlists, to change them. A player who has none yet gets an empty set. That counts as
     * a change to the player, so this must not be called while the server is looping over players.
     */
    @Nonnull
    public PlayerPlaylists playlistsOf(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> player) {
        return store.ensureAndGetComponent(player, playlistsType);
    }

    /** The ID of the playlist on the held instrument, or "" if there is none. */
    @Nonnull
    public String playingId(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> player) {
        PlaylistRun run = store.getComponent(player, runType);
        return run != null && InstrumentSongs.hasPlaylist(player, run.id()) ? run.playlistId() : "";
    }

    /** Starts a playlist on the held instrument, from its first song, or from a random one if shuffle is on. */
    public void play(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> player, @Nonnull Playlist playlist)
        throws PlaylistException {
        if (!InstrumentSongs.isHoldingInstrument(player)) {
            throw new PlaylistException("Hold an instrument to play a playlist.");
        }
        PlaylistRun run = new PlaylistRun(playlist.id());
        if (!playNext(store, player, run, playlist)) {
            throw new PlaylistException("\"" + playlist.name() + "\" has no songs to play.");
        }
        store.putComponent(player, runType, run);
    }

    /** Limits this system to players who are playing a playlist. */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return runType;
    }

    /** Called many times a second for each of those players, so the next song follows without a noticeable gap. */
    @Override
    public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                     @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
        Ref<EntityStore> player = chunk.getReferenceTo(index);
        PlaylistRun run = chunk.getComponent(index, runType);
        if (InstrumentSongs.needsNextSong(player, run.id())) {
            // Changing items and components has to wait until Hytale has finished looping over the players.
            commandBuffer.run(current -> songEnded(current, player, run));
        }
    }

    private void songEnded(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> player, @Nonnull PlaylistRun run) {
        if (!player.isValid()) {
            return;
        }
        String problem = null;
        try {
            Playlist playlist = playlistsOf(store, player).require(run.playlistId());
            if (!playNext(store, player, run, playlist)) {
                problem = "\"" + playlist.name() + "\" has no songs left to play.";
            }
        } catch (PlaylistException e) {
            // The playlist was deleted while it played.
            problem = e.getMessage();
        }
        if (problem != null) {
            InstrumentSongs.stop(player);
            store.tryRemoveComponent(player, runType);
            PlayerRef playerRef = store.getComponent(player, PlayerRef.getComponentType());
            if (playerRef != null) {
                playerRef.sendMessage(Message.raw("[COOP-Support-Melodies] Playlist stopped. " + problem));
            }
        }
    }

    /** Returns false if the playlist has no songs that can be played. */
    private static boolean playNext(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> player,
                                    @Nonnull PlaylistRun run, @Nonnull Playlist playlist) {
        String songId = run.next(playlist, id -> InstrumentSongs.exists(store, id), ThreadLocalRandom.current());
        return songId != null && InstrumentSongs.playFromPlaylist(player, songId, run.id());
    }
}
