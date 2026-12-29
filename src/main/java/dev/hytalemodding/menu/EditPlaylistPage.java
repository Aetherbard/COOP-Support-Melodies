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
import dev.hytalemodding.song.Song;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Where a player changes one playlist: its name, shuffle, songs and their order.
 *
 * Every change is saved straight away, so closing the page never loses anything. If the playlist is playing,
 * changes apply from the next song.
 */
public class EditPlaylistPage extends InteractiveCustomUIPage<EditPlaylistPage.Input> {

    private static final String FOLDER = "Pages/COOP-Support-Melodies/";
    private static final Value<String> MISSING_STYLE = Value.ref(FOLDER + "OrderSongRow.ui", "MissingStyle");

    private final MenuServices services;
    private final String playlistId;

    private String search = "";
    /** Where each visible song is in the list on the left, so we can change its tick. */
    private Map<String, Integer> rowOfSong = Map.of();
    /** The songs on the right, as the player sees them. If this differs from the playlist, the list needs redrawing. */
    private List<String> shownOrder = List.of();

    public EditPlaylistPage(@Nonnull PlayerRef player, @Nonnull MenuServices services, @Nonnull Playlist playlist) {
        super(player, CustomPageLifetime.CanDismiss, Input.CODEC);
        this.services = services;
        this.playlistId = playlist.id();
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder ui,
                      @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        ui.append(FOLDER + "EditPlaylist.ui");
        try {
            Playlist playlist = services.playlistPlayer().playlistsOf(store, ref).require(playlistId);
            ui.set("#Name.Value", playlist.name());
            ui.set("#Shuffle #CheckBox.Value", playlist.shuffle());
            List<Song> songs = InstrumentSongs.list(store, services.library()::uploaderOf);
            fillSongs(songs, playlist, ui, events);
            fillOrder(songs, playlist, ui, events);
        } catch (PlaylistException e) {
            ui.set("#Status.Text", e.getMessage());
        }

        // "@" asks the game to send what is in a box. "false" keeps the page usable while the player goes on.
        events.addEventBinding(CustomUIEventBindingType.ValueChanged, "#Name",
            EventData.of("Action", "Rename").append("@Text", "#Name.Value"), false);
        events.addEventBinding(CustomUIEventBindingType.ValueChanged, "#Search",
            EventData.of("Action", "Search").append("@Text", "#Search.Value"), false);
        events.addEventBinding(CustomUIEventBindingType.ValueChanged, "#Shuffle #CheckBox",
            EventData.of("Action", "Shuffle").append("@On", "#Shuffle #CheckBox.Value"), false);
        // The game adds SourceIndex and TargetIndex to this one by itself.
        events.addEventBinding(CustomUIEventBindingType.ElementReordered, "#Order", EventData.of("Action", "Move"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Back", EventData.of("Action", "Back"));
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Input input) {
        PlayerPlaylists playlists = services.playlistPlayer().playlistsOf(store, ref);
        Playlist playlist;
        try {
            playlist = playlists.require(playlistId);
        } catch (PlaylistException e) {
            // The playlist no longer exists, so there is nothing left to edit.
            Pages.open(ref, store, new PlaylistsPage(playerRef, services));
            return;
        }

        UICommandBuilder ui = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        List<Song> songs = InstrumentSongs.list(store, services.library()::uploaderOf);
        String status = "";

        switch (input.action) {
            case "Back" -> {
                Pages.open(ref, store, new PlaylistsPage(playerRef, services));
                return;
            }
            case "Rename" -> {
                try {
                    // This arrives for every letter the player types.
                    playlists.rename(playlist, input.text);
                } catch (PlaylistException e) {
                    status = e.getMessage() + " It is still called \"" + playlist.name() + "\".";
                }
            }
            case "Search" -> {
                search = input.text.trim().toLowerCase(Locale.ROOT);
                fillSongs(songs, playlist, ui, events);
            }
            case "Shuffle" -> playlist.setShuffle(input.on);
            case "Tick", "ClickName" -> {
                boolean add = input.on;
                if ("ClickName".equals(input.action)) {
                    add = !playlist.songIds().contains(input.songId);
                    // The game only changes the tick by itself when the player clicks the box.
                    setTick(input.songId, add, ui);
                }
                if (!add) {
                    playlist.remove(input.songId);
                } else if (InstrumentSongs.exists(store, input.songId)) {
                    playlist.add(input.songId);
                } else {
                    status = "That song is no longer available.";
                    fillSongs(songs, playlist, ui, events);
                }
            }
            case "Remove" -> {
                playlist.remove(input.songId);
                setTick(input.songId, false, ui);
            }
            case "Move" -> {
                // Positions only make sense if the player sees the real order. If not, it is redrawn below.
                if (shownOrder.equals(playlist.songIds()) && playlist.move(input.source, input.target)) {
                    // The game has already moved the row itself, so only the numbers need to change.
                    shownOrder = List.copyOf(playlist.songIds());
                    for (int i = 0; i < shownOrder.size(); i++) {
                        ui.set("#Order[" + i + "] #Position.Text", (i + 1) + ".");
                    }
                } else {
                    fillOrder(songs, playlist, ui, events);
                }
            }
            default -> {
            }
        }

        if (!shownOrder.equals(playlist.songIds())) {
            fillOrder(songs, playlist, ui, events);
        }
        ui.set("#Status.Text", status);
        sendUpdate(ui, events, false);
    }

    /** The left side: every song that matches the search, ticked if it is in the playlist. */
    private void fillSongs(@Nonnull List<Song> songs, @Nonnull Playlist playlist,
                           @Nonnull UICommandBuilder ui, @Nonnull UIEventBuilder events) {
        ui.clear("#Songs");
        rowOfSong = SongRows.fill(ui, "#Songs", 0, FOLDER + "TickSongRow.ui", songs, search, (row, song) -> {
            ui.set(row + " #Name.Text", song.name());
            ui.set(row + " #CheckBox.Value", playlist.songIds().contains(song.id()));
            events.addEventBinding(CustomUIEventBindingType.ValueChanged, row + " #CheckBox",
                EventData.of("Action", "Tick").append("Song", song.id()).append("@On", row + " #CheckBox.Value"), false);
            events.addEventBinding(CustomUIEventBindingType.Activating, row + " #Name",
                EventData.of("Action", "ClickName").append("Song", song.id()));
        });
    }

    private void setTick(@Nonnull String songId, boolean ticked, @Nonnull UICommandBuilder ui) {
        Integer row = rowOfSong.get(songId);
        // No row means that the search is hiding the song, or that it was deleted from the server.
        if (row != null) {
            ui.set("#Songs[" + row + "] #CheckBox.Value", ticked);
        }
    }

    /** The right side: the playlist's songs in order. */
    private void fillOrder(@Nonnull List<Song> songs, @Nonnull Playlist playlist,
                           @Nonnull UICommandBuilder ui, @Nonnull UIEventBuilder events) {
        Map<String, Song> songOfId = songs.stream().collect(Collectors.toMap(Song::id, Function.identity()));
        shownOrder = List.copyOf(playlist.songIds());
        ui.clear("#Order");
        for (int i = 0; i < shownOrder.size(); i++) {
            String id = shownOrder.get(i);
            Song song = songOfId.get(id);
            String row = "#Order[" + i + "]";
            ui.append("#Order", FOLDER + "OrderSongRow.ui");
            ui.set(row + " #Position.Text", (i + 1) + ".");
            if (song == null) {
                ui.set(row + " #Name.Text", "(no longer available)");
                ui.set(row + " #Name.Style", MISSING_STYLE);
            } else {
                ui.set(row + " #Name.Text", song.name());
            }
            events.addEventBinding(CustomUIEventBindingType.Activating, row + " #Remove",
                EventData.of("Action", "Remove").append("Song", id));
        }
    }

    /** What the player's game sends us. Only the fields for what they just did are filled in. */
    public static class Input {
        static final BuilderCodec<Input> CODEC = BuilderCodec.builder(Input.class, Input::new)
            .append(new KeyedCodec<>("Action", Codec.STRING), (input, value) -> input.action = value, input -> input.action).add()
            .append(new KeyedCodec<>("Song", Codec.STRING), (input, value) -> input.songId = value, input -> input.songId).add()
            .append(new KeyedCodec<>("@Text", Codec.STRING), (input, value) -> input.text = value, input -> input.text).add()
            .append(new KeyedCodec<>("@On", Codec.BOOLEAN), (input, value) -> input.on = value, input -> input.on).add()
            .append(new KeyedCodec<>("SourceIndex", Codec.INTEGER), (input, value) -> input.source = value, input -> input.source).add()
            .append(new KeyedCodec<>("TargetIndex", Codec.INTEGER), (input, value) -> input.target = value, input -> input.target).add()
            .build();

        private String action = "";
        private String songId = "";
        private String text = "";
        private boolean on;
        private int source = -1;
        private int target = -1;
    }
}
