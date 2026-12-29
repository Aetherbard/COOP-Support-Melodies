package dev.hytalemodding.song;

import javax.annotation.Nonnull;

/** An upload that was refused. The message is shown to the player, so it should say what to do next. */
public class UploadException extends Exception {

    public UploadException(@Nonnull String messageForPlayer) {
        super(messageForPlayer);
    }
}
