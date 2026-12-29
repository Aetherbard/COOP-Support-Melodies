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
import dev.hytalemodding.song.Song;
import dev.hytalemodding.song.SongPermissions;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The menu that opens when a player right-clicks an instrument: every song, with search, play, stop and edit.
 *
 * The page's look is in the .ui files. This class fills it in and reacts to clicks.
 * The game locks the page after a click until we answer, so every click must end in sendUpdate or a new page.
 */
public class SongListPage extends InteractiveCustomUIPage<SongListPage.Input> {

    private static final String FOLDER = "Pages/COOP-Support-Melodies/";
    private static final Value<String> NORMAL_STYLE = Value.ref(FOLDER + "SongRow.ui", "NormalStyle");
    private static final Value<String> PLAYING_STYLE = Value.ref(FOLDER + "SongRow.ui", "PlayingStyle");

    private String search = "";
    private String playingId = "";

    /** Where each visible song is in the list, so we can restyle one row without rebuilding them all. */
    private final Map<String, Integer> rowOfSong = new HashMap<>();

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
        playingId = currentSong(ref, songs);
        fillList(songs, ui, events);
        showStatus(songs, ui);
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

        if ("Edit".equals(input.action)) {
            Song song = find(songs, playingId);
            String problem = whyNotEditable(song);
            if (problem == null) {
                Pages.open(ref, store, new EditSongPage(playerRef, services, song));
            } else {
                showStatus(songs, ui);
                ui.set("#Status.Text", problem);
                sendUpdate(ui, events, false);
            }
            return;
        }

        if (input.search != null) {
            search = input.search.trim().toLowerCase(Locale.ROOT);
            fillList(songs, ui, events);
        } else {
            Song picked = find(songs, input.songId);
            boolean holdingInstrument = true;
            if (picked != null) {
                holdingInstrument = InstrumentSongs.play(ref, picked);
            } else if ("Stop".equals(input.action)) {
                holdingInstrument = InstrumentSongs.stop(ref);
            }

            styleRow(playingId, NORMAL_STYLE, ui);
            playingId = currentSong(ref, songs);
            styleRow(playingId, PLAYING_STYLE, ui);

            if (!holdingInstrument) {
                ui.set("#Status.Text", "Hold an instrument to play a song.");
            } else if (picked == null && input.songId != null) {
                ui.set("#Status.Text", "That song is no longer available.");
            } else {
                showStatus(songs, ui);
            }
        }
        sendUpdate(ui, events, false);
    }

    /** Rebuilds the rows, keeping only songs that match the search. */
    private void fillList(@Nonnull List<Song> songs, @Nonnull UICommandBuilder ui, @Nonnull UIEventBuilder events) {
        ui.clear("#Songs");
        rowOfSong.clear();

        List<Song> matches = songs.stream()
            .filter(song -> song.name().toLowerCase(Locale.ROOT).contains(search))
            .toList();

        int row = 0;
        Boolean section = null;
        for (Song song : matches) {
            // The songs arrive sorted, so a heading is needed whenever the kind of song changes.
            if (section == null || section != song.builtIn()) {
                section = song.builtIn();
                addHeading(row++, section ? "Built-in songs" : "Uploaded songs", ui);
            }
            String selector = "#Songs[" + row + "] #Play";
            ui.append("#Songs", FOLDER + "SongRow.ui");
            ui.set(selector + ".Text", song.name());
            events.addEventBinding(CustomUIEventBindingType.Activating, selector, EventData.of("Song", song.id()));
            rowOfSong.put(song.id(), row++);
        }
        if (matches.isEmpty()) {
            addHeading(row, "No songs found", ui);
        }
        styleRow(playingId, PLAYING_STYLE, ui);
    }

    private static void addHeading(int row, @Nonnull String text, @Nonnull UICommandBuilder ui) {
        ui.append("#Songs", FOLDER + "SongHeading.ui");
        ui.set("#Songs[" + row + "] #Heading.Text", text);
    }

    private void styleRow(@Nonnull String songId, @Nonnull Value<String> style, @Nonnull UICommandBuilder ui) {
        Integer row = rowOfSong.get(songId);
        // No row means nothing is playing, or the search is hiding that song.
        if (row != null) {
            ui.set("#Songs[" + row + "] #Play.Style", style);
        }
    }

    private void showStatus(@Nonnull List<Song> songs, @Nonnull UICommandBuilder ui) {
        Song playing = find(songs, playingId);
        ui.set("#Status.Text", playing == null ? "Pick a song to play it." : "Selected: " + playing.name());
        ui.set("#Stop.Disabled", playingId.isEmpty());

        String problem = whyNotEditable(playing);
        ui.set("#Edit.Disabled", problem != null);
        // This invisible cover lies over the greyed-out button and explains it when the mouse is on it.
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
            .append(new KeyedCodec<>("Action", Codec.STRING), (input, value) -> input.action = value, input -> input.action).add()
            .build();

        private String search;
        private String songId;
        private String action;
    }
}
