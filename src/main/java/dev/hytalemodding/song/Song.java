package dev.hytalemodding.song;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * One song a player can pick.
 *
 * @param id       how Ymmersive Melodies finds the song when it plays. It never changes, even if the name does
 * @param name     what players see
 * @param uploader the player who uploaded it, or null if it came with a mod
 */
public record Song(@Nonnull String id, @Nonnull String name, @Nullable UUID uploader) {

    public boolean builtIn() {
        return uploader == null;
    }
}
