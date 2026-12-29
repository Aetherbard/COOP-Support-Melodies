package dev.hytalemodding.playlist;

import javax.annotation.Nonnull;

/** A change to a playlist that was refused. The message is shown to the player, so write it for them. */
public class PlaylistException extends Exception {

    public PlaylistException(@Nonnull String message) {
        super(message);
    }
}
