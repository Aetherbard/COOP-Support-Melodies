package dev.hytalemodding.playlist;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * A named list of songs, in order.
 *
 * It remembers songs by ID, so a renamed song stays in the list. A deleted song's ID stays too, so anything that
 * reads a playlist must expect IDs of songs that no longer exist.
 */
public class Playlist {

    /** How a playlist is written to the player's save file. Renaming a key here would lose players' playlists. */
    static final BuilderCodec<Playlist> CODEC = BuilderCodec.builder(Playlist.class, Playlist::new)
        .append(new KeyedCodec<>("Id", Codec.STRING),
            (playlist, value) -> playlist.id = value, playlist -> playlist.id).add()
        .append(new KeyedCodec<>("Name", Codec.STRING),
            (playlist, value) -> playlist.name = value, playlist -> playlist.name).add()
        .append(new KeyedCodec<>("Shuffle", Codec.BOOLEAN),
            (playlist, value) -> playlist.shuffle = value, playlist -> playlist.shuffle).add()
        .append(new KeyedCodec<>("Songs", Codec.STRING_ARRAY),
            (playlist, value) -> playlist.songIds = new ArrayList<>(List.of(value)),
            playlist -> playlist.songIds.toArray(String[]::new)).add()
        .build();

    /** Never changes, even if the name does. A playlist that was saved without one gets this new one. */
    private String id = UUID.randomUUID().toString();
    private String name = "";
    private boolean shuffle;
    private List<String> songIds = new ArrayList<>();

    /** For CODEC, which fills in the fields afterwards. */
    private Playlist() {
    }

    Playlist(@Nonnull String name) {
        this.name = name;
    }

    @Nonnull
    Playlist copy() {
        Playlist copy = new Playlist(name);
        copy.id = id;
        copy.shuffle = shuffle;
        copy.songIds = new ArrayList<>(songIds);
        return copy;
    }

    @Nonnull
    public String id() {
        return id;
    }

    @Nonnull
    public String name() {
        return name;
    }

    public boolean shuffle() {
        return shuffle;
    }

    void setName(@Nonnull String name) {
        this.name = name;
    }

    public void setShuffle(boolean shuffle) {
        this.shuffle = shuffle;
    }

    @Nonnull
    public List<String> songIds() {
        return Collections.unmodifiableList(songIds);
    }

    /** Adds a song at the end. Does nothing if it is already in the playlist. */
    public void add(@Nonnull String songId) {
        if (!songIds.contains(songId)) {
            songIds.add(songId);
        }
    }

    /**
     * Moves a song to another place. Positions count from 0, and the target is where the song ends up.
     * Returns false if there is no such position.
     */
    public boolean move(int source, int target) {
        int size = songIds.size();
        if (source < 0 || source >= size || target < 0 || target >= size) {
            return false;
        }
        songIds.add(target, songIds.remove(source));
        return true;
    }

    public void remove(@Nonnull String songId) {
        songIds.remove(songId);
    }
}
