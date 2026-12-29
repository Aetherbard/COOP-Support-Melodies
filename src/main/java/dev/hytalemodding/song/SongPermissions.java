package dev.hytalemodding.song;

import com.hypixel.hytale.server.core.modules.singleplayer.SingleplayerModule;
import com.hypixel.hytale.server.core.permissions.PermissionsModule;

import javax.annotation.Nonnull;
import java.util.UUID;

/** Who may rename or delete a song. */
public final class SongPermissions {

    /** Operators have every permission, so they have this one too. Server owners can also give it to others. */
    private static final String EDIT_ANY_SONG = "coopsupportmelodies.editanysong";

    public static final String NOT_ALLOWED = "Only the player who uploaded this song, or an operator, can edit it.";

    private SongPermissions() {
    }

    /** The uploader, operators, and the host of a co-op session, who isn't an operator by default. */
    public static boolean mayEdit(@Nonnull UUID player, @Nonnull Song song) {
        if (song.builtIn()) {
            return false;
        }
        return player.equals(song.uploader())
            || SingleplayerModule.isOwner(player)
            || PermissionsModule.get().hasPermission(player, EDIT_ANY_SONG);
    }
}
