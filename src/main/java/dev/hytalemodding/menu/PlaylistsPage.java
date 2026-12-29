package dev.hytalemodding.menu;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.Value;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.instrument.InstrumentSongs;
import dev.hytalemodding.playlist.PlayerPlaylists;
import dev.hytalemodding.playlist.Playlist;
import dev.hytalemodding.playlist.PlaylistException;

import javax.annotation.Nonnull;
import java.util.List;

/** Shows a player their own playlists, to play, edit, make or delete one. */
public class PlaylistsPage extends InteractiveCustomUIPage<PlaylistsPage.Input> {

    private static final String FOLDER = "Pages/COOP-Support-Melodies/";
    private static final Value<String> NORMAL_STYLE = Value.ref(FOLDER + "PlaylistRow.ui", "NormalStyle");
    private static final Value<String> PLAYING_STYLE = Value.ref(FOLDER + "PlaylistRow.ui", "PlayingStyle");

    private final MenuServices services;

    /** The playlist that the "are you sure?" question is about. */
    private String deletingId = "";

    public PlaylistsPage(@Nonnull PlayerRef player, @Nonnull MenuServices services) {
        super(player, CustomPageLifetime.CanDismiss, Input.CODEC);
        this.services = services;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder ui,
                      @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        ui.append(FOLDER + "Playlists.ui");
        // "@" asks the game to send what is typed in the box.
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Create",
            EventData.of("Action", "Create").append("@Name", "#NewName.Value"));
        for (String button : new String[]{"Keep", "ConfirmDelete", "Back"}) {
            events.addEventBinding(CustomUIEventBindingType.Activating, "#" + button, EventData.of("Action", button));
        }
        fillList(ref, store, ui, events);
    }

    /** The game locks the page after a click until we answer, so every case must end in a page or an update. */
    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Input input) {
        if ("Back".equals(input.action)) {
            Pages.open(ref, store, new SongListPage(playerRef, services));
            return;
        }

        PlayerPlaylists playlists = services.playlistPlayer().playlistsOf(store, ref);
        UICommandBuilder ui = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        String status = "";
        try {
            switch (input.action) {
                case "Create" -> {
                    // A new playlist is empty, so go straight to where the player can add songs.
                    Pages.open(ref, store, new EditPlaylistPage(playerRef, services, playlists.create(input.name)));
                    return;
                }
                case "Edit" -> {
                    Pages.open(ref, store, new EditPlaylistPage(playerRef, services, playlists.require(input.playlistId)));
                    return;
                }
                case "Play" -> {
                    Playlist playlist = playlists.require(input.playlistId);
                    services.playlistPlayer().play(store, ref, playlist);
                    status = "Playing: " + playlist.name();
                }
                case "Delete" -> {
                    Playlist playlist = playlists.require(input.playlistId);
                    deletingId = playlist.id();
                    ui.set("#ConfirmText.Text", "Are you sure you want to delete the playlist \"" + playlist.name()
                        + "\"? This can't be undone. Its songs stay on the server.");
                }
                case "ConfirmDelete" -> {
                    Playlist playlist = playlists.require(deletingId);
                    playlists.delete(playlist);
                    status = "Deleted: " + playlist.name();
                }
                default -> {
                    // "Keep it" only goes back to the list.
                }
            }
        } catch (PlaylistException e) {
            status = e.getMessage();
        }

        // An error while opening the question leaves no question to ask, so the list stays visible.
        boolean confirming = "Delete".equals(input.action) && status.isEmpty();
        ui.set("#Main.Visible", !confirming);
        ui.set("#Confirm.Visible", confirming);
        // Rebuilt every time, because the music may have changed or stopped by itself since the last time.
        fillList(ref, store, ui, events);
        ui.set("#Status.Text", status);
        sendUpdate(ui, events, false);
    }

    private void fillList(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                          @Nonnull UICommandBuilder ui, @Nonnull UIEventBuilder events) {
        List<Playlist> playlists = services.playlistPlayer().playlistsOf(store, ref).all();
        String playingId = services.playlistPlayer().playingId(store, ref);

        ui.clear("#Playlists");
        for (int i = 0; i < playlists.size(); i++) {
            Playlist playlist = playlists.get(i);
            boolean playing = playlist.id().equals(playingId);
            // Deleted songs can still be in a playlist, but they can't be played, so don't count them.
            long songs = playlist.songIds().stream().filter(id -> InstrumentSongs.exists(store, id)).count();

            String row = "#Playlists[" + i + "]";
            ui.append("#Playlists", FOLDER + "PlaylistRow.ui");
            ui.set(row + " #Name.Text", playlist.name() + (playing ? " (playing)" : ""));
            ui.set(row + " #Name.Style", playing ? PLAYING_STYLE : NORMAL_STYLE);
            ui.set(row + " #Info.Text", songs + (songs == 1 ? " song" : " songs"));
            for (String button : new String[]{"Play", "Edit", "Delete"}) {
                events.addEventBinding(CustomUIEventBindingType.Activating, row + " #" + button,
                    EventData.of("Action", button).append("Playlist", playlist.id()));
            }
        }
        if (playlists.isEmpty()) {
            SongRows.addHeading(ui, "#Playlists", 0, "You have no playlists yet. Type a name below to make one.");
        }
    }

    /** What the player's game sends us when they press a button. */
    public static class Input {
        static final BuilderCodec<Input> CODEC = BuilderCodec.builder(Input.class, Input::new)
            .append(new KeyedCodec<>("Action", Codec.STRING), (input, value) -> input.action = value, input -> input.action).add()
            .append(new KeyedCodec<>("Playlist", Codec.STRING), (input, value) -> input.playlistId = value, input -> input.playlistId).add()
            .append(new KeyedCodec<>("@Name", Codec.STRING), (input, value) -> input.name = value, input -> input.name).add()
            .build();

        private String action = "";
        private String playlistId = "";
        private String name = "";
    }
}
