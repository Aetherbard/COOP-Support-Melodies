package dev.hytalemodding.menu;

import dev.hytalemodding.playlist.PlaylistPlayer;
import dev.hytalemodding.song.SongLibrary;

import javax.annotation.Nonnull;

/** What our pages need from the rest of the mod. Each page hands it on to the next page it opens. */
public record MenuServices(@Nonnull SongLibrary library, @Nonnull PlaylistPlayer playlistPlayer) {
}
