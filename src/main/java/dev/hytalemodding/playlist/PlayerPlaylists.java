package dev.hytalemodding.playlist;

import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.codec.codecs.array.ArrayCodec;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.song.SongLibrary;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * All of one player's playlists.
 *
 * This is a component: data attached to the player. Because it is registered with an ID and a CODEC, Hytale saves
 * it in the player's own save file and loads it when they join. So mod updates don't reset it, and it follows the
 * player to every world on the server.
 */
public class PlayerPlaylists implements Component<EntityStore> {

    /** The name of this data in the save file. Changing it would lose everyone's playlists. */
    public static final String ID = "CoopSupportMelodies_Playlists";

    public static final BuilderCodec<PlayerPlaylists> CODEC = BuilderCodec.builder(PlayerPlaylists.class, PlayerPlaylists::new)
        .append(new KeyedCodec<>("Playlists", new ArrayCodec<>(Playlist.CODEC, Playlist[]::new)),
            (data, value) -> data.playlists = new ArrayList<>(List.of(value)),
            data -> data.playlists.toArray(Playlist[]::new)).add()
        .build();

    private List<Playlist> playlists = new ArrayList<>();

    @Nonnull
    public List<Playlist> all() {
        return Collections.unmodifiableList(playlists);
    }

    @Nonnull
    public Playlist create(@Nonnull String typedName) throws PlaylistException {
        Playlist playlist = new Playlist(checkName(typedName, null));
        playlists.add(playlist);
        return playlist;
    }

    public void rename(@Nonnull Playlist playlist, @Nonnull String typedName) throws PlaylistException {
        playlist.setName(checkName(typedName, playlist));
    }

    /**
     * Tidies a name and makes sure no other playlist has it.
     *
     * @param renaming the playlist that may keep its own name, or null for a new one
     */
    @Nonnull
    private String checkName(@Nonnull String typedName, @Nullable Playlist renaming) throws PlaylistException {
        String name = SongLibrary.cleanName(typedName);
        if (name.isEmpty()) {
            throw new PlaylistException("Type a name for the playlist.");
        }
        if (playlists.stream().anyMatch(playlist -> playlist != renaming && playlist.name().equalsIgnoreCase(name))) {
            throw new PlaylistException("You already have a playlist called \"" + name + "\".");
        }
        return name;
    }

    /** Finds a playlist by its hidden ID, which stays the same when its name changes. */
    @Nonnull
    public Playlist require(@Nonnull String id) throws PlaylistException {
        return playlists.stream().filter(playlist -> playlist.id().equals(id)).findFirst()
            .orElseThrow(() -> new PlaylistException("That playlist has been deleted."));
    }

    public void delete(@Nonnull Playlist playlist) {
        playlists.remove(playlist);
    }

    /** Hytale copies a player's data, for example when saving. The copy must not share any lists with this one. */
    @Nonnull
    @Override
    public Component<EntityStore> clone() {
        PlayerPlaylists copy = new PlayerPlaylists();
        playlists.forEach(playlist -> copy.playlists.add(playlist.copy()));
        return copy;
    }
}
