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
import dev.hytalemodding.playlist.Playlist;
import dev.hytalemodding.playlist.PlaylistException;
import dev.hytalemodding.song.Song;
import dev.hytalemodding.song.SongPermissions;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The menu that opens when a player right-clicks an instrument: the player's playlists
 * and every song, with search, play, stop and edit.
 *
 * The page's look is in the .ui files. This class fills it in and reacts to clicks.
 * The game locks the page after a click until we answer, so every click must end in sendUpdate or a new page.
 */
public class SongListPage extends InteractiveCustomUIPage<SongListPage.Input> {

    private static final String FOLDER = "Pages/COOP-Support-Melodies/";
    private static final Value<String> NORMAL_STYLE = Value.ref(FOLDER + "SongRow.ui", "NormalStyle");
    private static final Value<String> PLAYING_STYLE = Value.ref(FOLDER + "SongRow.ui", "PlayingStyle");

    private static final String NO_INSTRUMENT = "Hold an instrument to play a song.";

    private String search = "";
    private String playingId = "";
    /** The playlist that the current song belongs to, or "" if the song was picked on its own. */
    private String playingPlaylistId = "";

    /** Where each visible song is in the list, so we can restyle one row without rebuilding them all. */
    private Map<String, Integer> rowOfSong = Map.of();
    private final Map<String, Integer> rowOfPlaylist = new HashMap<>();

    private final MenuServices services;

    /** Shown at the bottom when the page opens, instead of the usual text. Null for none. */
    @Nullable
    private final String notice;

    public SongListPage(@Nonnull PlayerRef player, @Nonnull MenuServices services) {
        this(player, services, null);
    }

    SongListPage(@Nonnull PlayerRef player, @Nonnull MenuServices services, @Nullable String notice) {
        super(player, CustomPageLifetime.CanDismiss, Input.CODEC);
        this.services = services;
        this.notice = notice;
    }

    /**
     * A right-click opens this page while the server is looping over all players. Only reading is allowed then:
     * anything that changes a component throws an error, and the server removes the player.
     */
    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder ui,
                      @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        ui.append(FOLDER + "SongList.ui");
        // "@" asks the game to send what is typed in the box. "false" keeps the page usable while the player types.
        events.addEventBinding(CustomUIEventBindingType.ValueChanged, "#Search",
            EventData.of("@Search", "#Search.Value"), false);
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Stop", EventData.of("Action", "Stop"));
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Upload", EventData.of("Action", "Upload"));
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Edit", EventData.of("Action", "Edit"));
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Playlists", EventData.of("Action", "Playlists"));

        List<Song> songs = InstrumentSongs.list(store, services.library()::uploaderOf);
        List<Playlist> playlists = services.playlistPlayer().readPlaylists(store, ref);
        playingId = currentSong(ref, songs);
        playingPlaylistId = services.playlistPlayer().playingId(store, ref);
        fillList(playlists, songs, ui, events);
        showStatus(playlists, songs, ui);
        if (notice != null) {
            ui.set("#Status.Text", notice);
        }
    }

    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Input input) {
        if ("Upload".equals(input.action)) {
            Pages.open(ref, store, new UploadPage(playerRef, services));
            return;
        }
        if ("Playlists".equals(input.action)) {
            Pages.open(ref, store, new PlaylistsPage(playerRef, services));
            return;
        }

        UICommandBuilder ui = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        List<Song> songs = InstrumentSongs.list(store, services.library()::uploaderOf);
        List<Playlist> playlists = services.playlistPlayer().readPlaylists(store, ref);

        if ("Edit".equals(input.action)) {
            Song song = find(songs, playingId);
            String problem = whyNotEditable(song);
            if (problem == null) {
                Pages.open(ref, store, new EditSongPage(playerRef, services, song));
            } else {
                showStatus(playlists, songs, ui);
                ui.set("#Status.Text", problem);
                sendUpdate(ui, events, false);
            }
            return;
        }

        if (input.search != null) {
            search = input.search.trim().toLowerCase(Locale.ROOT);
            fillList(playlists, songs, ui, events);
        } else {
            Song picked = find(songs, input.songId);
            String problem = null;
            if (input.playlistId != null) {
                problem = playPlaylist(ref, store, input.playlistId);
            } else if (picked != null) {
                problem = InstrumentSongs.play(ref, picked) ? null : NO_INSTRUMENT;
            } else if ("Stop".equals(input.action)) {
                problem = InstrumentSongs.stop(ref) ? null : NO_INSTRUMENT;
            } else if (input.songId != null) {
                problem = "That song is no longer available.";
            }

            stylePlayingRows(NORMAL_STYLE, ui);
            playingId = currentSong(ref, songs);
            playingPlaylistId = services.playlistPlayer().playingId(store, ref);
            stylePlayingRows(PLAYING_STYLE, ui);

            showStatus(playlists, songs, ui);
            if (problem != null) {
                ui.set("#Status.Text", problem);
            }
        }
        sendUpdate(ui, events, false);
    }

    /** Starts a playlist. Returns why that didn't work, or null if it did. */
    @Nullable
    private String playPlaylist(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull String id) {
        try {
            services.playlistPlayer().play(store, ref, services.playlistPlayer().playlistsOf(store, ref).require(id));
            return null;
        } catch (PlaylistException e) {
            return e.getMessage();
        }
    }

    /** Rebuilds the rows: playlists first, then songs. Only names that match the search are kept. */
    private void fillList(@Nonnull List<Playlist> playlists, @Nonnull List<Song> songs,
                          @Nonnull UICommandBuilder ui, @Nonnull UIEventBuilder events) {
        ui.clear("#Songs");
        int rows = fillPlaylists(playlists, ui, events);
        rowOfSong = SongRows.fill(ui, "#Songs", rows, FOLDER + "SongRow.ui", songs, search, (row, song) -> {
            ui.set(row + " #Play.Text", song.name());
            events.addEventBinding(CustomUIEventBindingType.Activating, row + " #Play", EventData.of("Song", song.id()));
        });
        stylePlayingRows(PLAYING_STYLE, ui);
    }

    /** Returns how many rows it added. */
    private int fillPlaylists(@Nonnull List<Playlist> playlists, @Nonnull UICommandBuilder ui, @Nonnull UIEventBuilder events) {
        rowOfPlaylist.clear();
        List<Playlist> found = playlists.stream()
            .filter(playlist -> playlist.name().toLowerCase(Locale.ROOT).contains(search)).toList();
        // Without a search, the heading is there even if there are no playlists yet, because it is also a button.
        if (found.isEmpty() && !search.isEmpty()) {
            return 0;
        }
        ui.append("#Songs", FOLDER + "PlaylistsHeading.ui");
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Songs[0] #Open", EventData.of("Action", "Playlists"));
        int row = 1;
        for (Playlist playlist : found) {
            String selector = "#Songs[" + row + "]";
            ui.append("#Songs", FOLDER + "SongRow.ui");
            ui.set(selector + " #Play.Text", playlist.name());
            events.addEventBinding(CustomUIEventBindingType.Activating, selector + " #Play",
                EventData.of("Playlist", playlist.id()));
            rowOfPlaylist.put(playlist.id(), row++);
        }
        return row;
    }

    /** Changes the look of the current song, and of the playlist it belongs to. */
    private void stylePlayingRows(@Nonnull Value<String> style, @Nonnull UICommandBuilder ui) {
        styleRow(rowOfSong.get(playingId), style, ui);
        styleRow(rowOfPlaylist.get(playingPlaylistId), style, ui);
    }

    private static void styleRow(@Nullable Integer row, @Nonnull Value<String> style, @Nonnull UICommandBuilder ui) {
        // No row means nothing is playing, or the search is hiding it.
        if (row != null) {
            ui.set("#Songs[" + row + "] #Play.Style", style);
        }
    }

    private void showStatus(@Nonnull List<Playlist> playlists, @Nonnull List<Song> songs, @Nonnull UICommandBuilder ui) {
        Song playing = find(songs, playingId);
        String status = playing == null ? "Pick a song or playlist to play it." : "Selected: " + playing.name();
        for (Playlist playlist : playlists) {
            if (playlist.id().equals(playingPlaylistId)) {
                status = "Playing playlist: " + playlist.name();
            }
        }
        ui.set("#Status.Text", status);

        // The invisible covers lie over the greyed-out buttons and explain them when the mouse is on them.
        ui.set("#Stop.Disabled", playingId.isEmpty());
        ui.set("#StopBlocked.Visible", playingId.isEmpty());

        String problem = whyNotEditable(playing);
        ui.set("#Edit.Disabled", problem != null);
        ui.set("#EditBlocked.Visible", problem != null);
        ui.set("#EditBlocked.TooltipText", problem == null ? "" : problem);
    }

    /** Why this player can't edit the selected song, or null if they can. */
    @Nullable
    private String whyNotEditable(@Nullable Song song) {
        if (song == null) {
            return "Pick a song first, then you can edit it.";
        }
        if (song.builtIn()) {
            return "Built-in songs can't be edited.";
        }
        return SongPermissions.mayEdit(playerRef.getUuid(), song) ? null : SongPermissions.NOT_ALLOWED;
    }

    /** The song on the held instrument, or "" if there is none or it has been deleted. */
    @Nonnull
    private static String currentSong(@Nonnull Ref<EntityStore> ref, @Nonnull List<Song> songs) {
        Song song = find(songs, InstrumentSongs.current(ref));
        return song == null ? "" : song.id();
    }

    @Nullable
    private static Song find(@Nonnull List<Song> songs, @Nullable String id) {
        return songs.stream().filter(song -> song.id().equals(id)).findFirst().orElse(null);
    }

    /** What the player's game sends us. Only the field for what they just did is filled in. */
    public static class Input {
        static final BuilderCodec<Input> CODEC = BuilderCodec.builder(Input.class, Input::new)
            .append(new KeyedCodec<>("@Search", Codec.STRING), (input, value) -> input.search = value, input -> input.search).add()
            .append(new KeyedCodec<>("Song", Codec.STRING), (input, value) -> input.songId = value, input -> input.songId).add()
            .append(new KeyedCodec<>("Playlist", Codec.STRING), (input, value) -> input.playlistId = value, input -> input.playlistId).add()
            .append(new KeyedCodec<>("Action", Codec.STRING), (input, value) -> input.action = value, input -> input.action).add()
            .build();

        private String search;
        private String songId;
        private String playlistId;
        private String action;
    }
}
