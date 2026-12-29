package dev.hytalemodding.song;

import javax.annotation.Nonnull;

/** An upload, new name or deletion that was refused. The message is shown to the player, so it should say what to do next. */
public class SongException extends Exception {

    public SongException(@Nonnull String messageForPlayer) {
        super(messageForPlayer);
    }
}
