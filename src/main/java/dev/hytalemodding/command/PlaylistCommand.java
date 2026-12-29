package dev.hytalemodding.command;

import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractCommandCollection;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.instrument.InstrumentSongs;
import dev.hytalemodding.playlist.PlayerPlaylists;
import dev.hytalemodding.playlist.Playlist;
import dev.hytalemodding.playlist.PlaylistException;
import dev.hytalemodding.playlist.PlaylistPlayer;
import dev.hytalemodding.song.Song;
import dev.hytalemodding.song.SongLibrary;

import javax.annotation.Nonnull;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * /playlist and everything under it. These are simple commands for testing playlists until the menu can edit them.
 * Everyone may use them, because they only touch the player's own playlists.
 */
public class PlaylistCommand extends AbstractCommandCollection {

    private final ComponentType<EntityStore, PlayerPlaylists> playlistsType;
    private final SongLibrary library;
    private final PlaylistPlayer player;

    public PlaylistCommand(@Nonnull ComponentType<EntityStore, PlayerPlaylists> playlistsType,
                           @Nonnull SongLibrary library, @Nonnull PlaylistPlayer player) {
        super("playlist", "Makes and changes your playlists. Put names with spaces in \"quotes\"");
        this.playlistsType = playlistsType;
        this.library = library;
        this.player = player;
        requireNoPermission();
        addSubCommand(new Create());
        addSubCommand(new Add());
        addSubCommand(new Remove());
        addSubCommand(new Show());
        addSubCommand(new Shuffle());
        addSubCommand(new Play());
        addSubCommand(new Delete());
    }

    private class Create extends Action {
        private final RequiredArg<String> name = playlistArg();

        Create() {
            super("create", "Makes an empty playlist");
        }

        @Override
        String run(@Nonnull CommandContext context, @Nonnull PlayerPlaylists playlists, @Nonnull List<Song> songs)
            throws PlaylistException {
            return "Created playlist \"" + playlists.create(textOf(name, context)).name() + "\".";
        }
    }

    private class Add extends Action {
        private final RequiredArg<String> name = playlistArg();
        private final RequiredArg<String> song = withRequiredArg("song", "The song's name, or part of it", ArgTypes.STRING);

        Add() {
            super("add", "Adds a song to the end of a playlist");
        }

        @Override
        String run(@Nonnull CommandContext context, @Nonnull PlayerPlaylists playlists, @Nonnull List<Song> songs)
            throws PlaylistException {
            Playlist playlist = playlists.get(textOf(name, context));
            Song found = findSong(songs, textOf(song, context));
            if (!playlist.add(found.id())) {
                throw new PlaylistException("\"" + found.name() + "\" is already in \"" + playlist.name() + "\".");
            }
            return "Added \"" + found.name() + "\" to \"" + playlist.name() + "\".";
        }
    }

    private class Remove extends Action {
        private final RequiredArg<String> name = playlistArg();
        private final RequiredArg<String> song = withRequiredArg("song",
            "The song's name, part of it, or its number in /playlist show", ArgTypes.STRING);

        Remove() {
            super("remove", "Takes a song out of a playlist");
        }

        @Override
        String run(@Nonnull CommandContext context, @Nonnull PlayerPlaylists playlists, @Nonnull List<Song> songs)
            throws PlaylistException {
            Playlist playlist = playlists.get(textOf(name, context));
            String songId = findInPlaylist(playlist, songs, textOf(song, context));
            playlist.remove(songId);
            return "Removed \"" + nameOf(songs, songId) + "\" from \"" + playlist.name() + "\".";
        }
    }

    private class Show extends Action {
        Show() {
            super("show", "Lists your playlists and their songs");
        }

        @Override
        String run(@Nonnull CommandContext context, @Nonnull PlayerPlaylists playlists, @Nonnull List<Song> songs) {
            if (playlists.all().isEmpty()) {
                return "You have no playlists yet. Make one with /playlist create <name>";
            }
            StringBuilder text = new StringBuilder("Your playlists:");
            for (Playlist playlist : playlists.all()) {
                text.append("\n").append(playlist.name()).append(playlist.shuffle() ? " (shuffle on)" : "");
                int number = 1;
                for (String songId : playlist.songIds()) {
                    text.append("\n  ").append(number++).append(". ").append(nameOf(songs, songId));
                }
                if (playlist.songIds().isEmpty()) {
                    text.append("\n  (empty)");
                }
            }
            return text.toString();
        }
    }

    private class Shuffle extends Action {
        private final RequiredArg<String> name = playlistArg();

        Shuffle() {
            super("shuffle", "Turns shuffle on or off for a playlist");
        }

        @Override
        String run(@Nonnull CommandContext context, @Nonnull PlayerPlaylists playlists, @Nonnull List<Song> songs)
            throws PlaylistException {
            Playlist playlist = playlists.get(textOf(name, context));
            playlist.setShuffle(!playlist.shuffle());
            return "Shuffle is now " + (playlist.shuffle() ? "on" : "off") + " for \"" + playlist.name() + "\".";
        }
    }

    private class Play extends Action {
        private final RequiredArg<String> name = playlistArg();

        Play() {
            super("play", "Plays a playlist on the instrument you are holding, until you stop it");
        }

        @Override
        String run(@Nonnull CommandContext context, @Nonnull PlayerPlaylists playlists, @Nonnull List<Song> songs)
            throws PlaylistException {
            Playlist playlist = playlists.get(textOf(name, context));
            Ref<EntityStore> musician = context.senderAsPlayerRef();
            player.play(musician.getStore(), musician, playlist);
            return "Playing \"" + playlist.name() + "\"" + (playlist.shuffle() ? " with shuffle on." : ".");
        }
    }

    private class Delete extends Action {
        private final RequiredArg<String> name = playlistArg();

        Delete() {
            super("delete", "Deletes a whole playlist. Its songs stay on the server");
        }

        @Override
        String run(@Nonnull CommandContext context, @Nonnull PlayerPlaylists playlists, @Nonnull List<Song> songs)
            throws PlaylistException {
            Playlist playlist = playlists.get(textOf(name, context));
            playlists.delete(playlist);
            return "Deleted playlist \"" + playlist.name() + "\".";
        }
    }

    /** The part every command above shares: getting the player's playlists and answering in chat. */
    private abstract class Action extends AbstractPlayerCommand {

        Action(@Nonnull String name, @Nonnull String description) {
            super(name, description);
            requireNoPermission();
        }

        /** Does the work and returns the answer for the player. */
        abstract String run(@Nonnull CommandContext context, @Nonnull PlayerPlaylists playlists, @Nonnull List<Song> songs)
            throws PlaylistException;

        @Nonnull
        RequiredArg<String> playlistArg() {
            return withRequiredArg("playlist", "The playlist's name", ArgTypes.STRING);
        }

        @Override
        protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
                               @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef playerRef, @Nonnull World world) {
            String answer;
            try {
                // Gives the player an empty set of playlists the first time.
                PlayerPlaylists playlists = store.ensureAndGetComponent(ref, playlistsType);
                answer = run(context, playlists, InstrumentSongs.list(store, library::uploaderOf));
            } catch (PlaylistException e) {
                answer = e.getMessage();
            }
            context.sendMessage(Message.raw("[COOP-Support-Melodies] " + answer));
        }
    }

    /** What the player typed. Hytale keeps the quotes around a name with spaces, so we take them off. */
    @Nonnull
    private static String textOf(@Nonnull RequiredArg<String> arg, @Nonnull CommandContext context) {
        String text = arg.get(context);
        boolean quoted = text.length() >= 2 && (text.startsWith("\"") && text.endsWith("\"")
            || text.startsWith("'") && text.endsWith("'"));
        return quoted ? text.substring(1, text.length() - 1) : text;
    }

    /** Finds the one song a player means. An exact name wins, so "Song" can be picked even if "Song 2" exists. */
    @Nonnull
    private static Song findSong(@Nonnull List<Song> songs, @Nonnull String typed) throws PlaylistException {
        String text = typed.strip().toLowerCase(Locale.ROOT);
        List<Song> matches = songs.stream().filter(song -> song.name().equalsIgnoreCase(text)).toList();
        if (matches.isEmpty()) {
            matches = songs.stream().filter(song -> song.name().toLowerCase(Locale.ROOT).contains(text)).toList();
        }
        if (matches.isEmpty()) {
            throw new PlaylistException("No song found with \"" + typed + "\" in its name.");
        }
        if (matches.size() > 1) {
            String names = matches.stream().limit(5).map(Song::name).collect(Collectors.joining(", "));
            throw new PlaylistException(matches.size() + " songs match \"" + typed + "\". Type more of the name: "
                + names + (matches.size() > 5 ? ", ..." : ""));
        }
        return matches.getFirst();
    }

    /** Like findSong, but only looks in one playlist. It also takes a number, so deleted songs can be removed too. */
    @Nonnull
    private static String findInPlaylist(@Nonnull Playlist playlist, @Nonnull List<Song> songs, @Nonnull String typed)
        throws PlaylistException {
        List<String> ids = playlist.songIds();
        if (typed.matches("\\d{1,6}")) {
            int number = Integer.parseInt(typed);
            if (number >= 1 && number <= ids.size()) {
                return ids.get(number - 1);
            }
        }
        List<Song> inPlaylist = ids.stream().flatMap(id -> withId(songs, id)).toList();
        return findSong(inPlaylist, typed).id();
    }

    @Nonnull
    private static String nameOf(@Nonnull List<Song> songs, @Nonnull String songId) {
        return withId(songs, songId).map(Song::name).findFirst().orElse("(no longer available)");
    }

    @Nonnull
    private static Stream<Song> withId(@Nonnull List<Song> songs, @Nonnull String songId) {
        return songs.stream().filter(song -> song.id().equals(songId));
    }
}
