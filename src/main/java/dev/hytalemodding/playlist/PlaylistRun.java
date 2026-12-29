package dev.hytalemodding.playlist;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * Attached to a player while they play a playlist. It remembers where they are, and picks the next song.
 *
 * It is registered without a codec, so it is never saved: leaving the server ends the playlist.
 * Songs are picked one at a time from the playlist as it is at that moment, so edits work while it plays.
 */
public class PlaylistRun implements Component<EntityStore> {

    /** Written on the instrument too, so we can recognise the instrument this playlist plays on. */
    private String id = UUID.randomUUID().toString();
    private String playlistName = "";

    private String currentSong = "";
    /** Where the current song was in the playlist, in case it gets removed while it plays. */
    private int position = -1;
    /** The songs played since the last reshuffle. */
    private Set<String> played = new HashSet<>();

    /** For Hytale, which needs a way to make an empty one. */
    public PlaylistRun() {
    }

    PlaylistRun(@Nonnull String playlistName) {
        this.playlistName = playlistName;
    }

    @Nonnull
    String id() {
        return id;
    }

    @Nonnull
    String playlistName() {
        return playlistName;
    }

    /**
     * Picks the next song and makes it the current one. After the last song it starts over.
     *
     * @param exists whether a song can still be played. Deleted songs are skipped
     * @return the song's ID, or null if the playlist has no songs left to play
     */
    @Nullable
    String next(@Nonnull Playlist playlist, @Nonnull Predicate<String> exists, @Nonnull RandomGenerator random) {
        String next = playlist.shuffle()
            ? nextShuffled(playlist.songIds().stream().filter(exists).toList(), random)
            : nextInOrder(playlist.songIds(), exists);
        if (next != null) {
            currentSong = next;
            position = playlist.songIds().indexOf(next);
            played.add(next);
        }
        return next;
    }

    @Nullable
    private String nextInOrder(@Nonnull List<String> songs, @Nonnull Predicate<String> exists) {
        int current = songs.indexOf(currentSong);
        // If the current song was removed, the song after it has moved into its place.
        int start = current >= 0 ? current + 1 : Math.max(position, 0);
        for (int i = 0; i < songs.size(); i++) {
            // "%" wraps around to the first song after the last one.
            String song = songs.get((start + i) % songs.size());
            if (exists.test(song)) {
                return song;
            }
        }
        return null;
    }

    /** Picks a random song that hasn't had its turn yet, so every song plays once before any plays again. */
    @Nullable
    private String nextShuffled(@Nonnull List<String> songs, @Nonnull RandomGenerator random) {
        List<String> choices = songs.stream().filter(song -> !played.contains(song)).toList();
        if (choices.isEmpty()) {
            // Everything has played, so a new round starts. Don't open it with the song that just ended.
            played.clear();
            choices = songs.size() > 1 ? songs.stream().filter(song -> !song.equals(currentSong)).toList() : songs;
        }
        return choices.isEmpty() ? null : choices.get(random.nextInt(choices.size()));
    }

    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        PlaylistRun copy = new PlaylistRun(playlistName);
        copy.id = id;
        copy.currentSong = currentSong;
        copy.position = position;
        copy.played = new HashSet<>(played);
        return copy;
    }
}
