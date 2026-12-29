package dev.hytalemodding.song;

import com.hypixel.hytale.logger.HytaleLogger;
import dev.hytalemodding.instrument.UploadedMelodies;
import org.bson.BsonDocument;
import org.bson.BsonString;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Stream;

/**
 * Every song uploaded through our menu. They belong to the whole server, so they can be played in every world.
 *
 * Each song is two files in the mod's "songs" folder: the MIDI file, and a small .json file with its name and
 * uploader. That is the layout Ymmersive Melodies uses for its built-in songs, so it can load ours the same way.
 */
public class SongLibrary {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final int MAX_NAME_LENGTH = 60;

    /**
     * The largest MIDI file a player can upload, in bytes, measured after unpacking.
     *
     * NOTE FOR CLAUDE: this is a deliberate exception to the rule that numbers belong in CoopSupportMelodiesConfig.
     * It isn't a balance setting. It is a security limit that stops one upload from slowing down or filling up the
     * server, so it stays here, where nobody can raise it by accident. The developer chose both this and the value.
     */
    private static final int MAX_MIDI_BYTES = 100_000;

    // Hytale treats "$Author" as a note for humans and ignores it, so we can keep the uploader's ID there.
    private static final String NAME_KEY = "Name";
    private static final String UPLOADER_KEY = "$Author";

    private final Path folder;
    private final String modId;

    /** Songs by ID. This kind of map can be read by many worlds at once while an upload adds to it. */
    private final Map<String, Entry> songs = new ConcurrentHashMap<>();

    private record Entry(@Nonnull String name, @Nonnull UUID uploader) {
    }

    public SongLibrary(@Nonnull Path modFolder, @Nonnull String modId) {
        this.folder = modFolder.resolve("songs");
        this.modId = modId;
    }

    /** The player who uploaded a song, or null if the song isn't in this library. */
    @Nullable
    public UUID uploaderOf(@Nonnull String id) {
        Entry entry = songs.get(id);
        return entry == null ? null : entry.uploader();
    }

    /** Loads the saved songs. Call once at startup, after Ymmersive Melodies is ready. */
    public synchronized void loadAll() {
        if (!Files.isDirectory(folder)) {
            return;
        }
        Map<String, Entry> found = new ConcurrentHashMap<>();
        List<Path> files = new ArrayList<>();
        try (Stream<Path> paths = Files.list(folder)) {
            for (Path file : paths.filter(path -> path.toString().endsWith(".json")).toList()) {
                String id = file.getFileName().toString().replaceFirst("\\.json$", "");
                try {
                    BsonDocument json = BsonDocument.parse(Files.readString(file));
                    Entry entry = new Entry(json.getString(NAME_KEY).getValue(),
                        UUID.fromString(json.getString(UPLOADER_KEY).getValue()));
                    if (Files.exists(midiFile(id))) {
                        found.put(id, entry);
                        files.add(file);
                    } else {
                        LOGGER.at(Level.WARNING).log("Skipped song %s: its .midi file is missing", id);
                    }
                } catch (IOException | RuntimeException e) {
                    // One damaged file must not stop the other songs, or the server, from loading.
                    LOGGER.at(Level.WARNING).withCause(e).log("Skipped song %s: its .json file can't be read", id);
                }
            }
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).withCause(e).log("Could not read the songs folder");
        }

        Set<String> loaded = UploadedMelodies.load(modId, files);
        found.keySet().retainAll(loaded);
        songs.putAll(found);
        LOGGER.at(Level.INFO).log("Loaded %d uploaded songs", songs.size());
    }

    /**
     * Checks, saves and loads a new song. This reads and writes files and waits for every world to finish its
     * current tick, so never call it on a world's thread.
     * "synchronized" makes uploads take turns, so two at once can't both add the same song.
     *
     * @param typedName the name the player typed, or blank to use the file's name
     */
    @Nonnull
    public synchronized Song upload(@Nonnull UUID uploader, @Nonnull String typedName, @Nonnull String pasted)
        throws SongException {
        SongUpload upload = SongUpload.read(pasted, MAX_MIDI_BYTES);
        if (!UploadedMelodies.hasNotes(upload.midi())) {
            throw new SongException("That file isn't a MIDI song, or it has no notes in it.");
        }
        String copy = UploadedMelodies.findCopy(upload.midi());
        if (copy != null) {
            throw new SongException("This song is already in the list, as \"" + copy + "\".");
        }

        Entry entry = new Entry(checkName(typedName.isBlank() ? upload.fileName() : typedName, uploader, null), uploader);

        // Capital letters only, because Hytale logs a warning about IDs with small letters after a "_".
        String id = "Coop_Song_" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        try {
            Files.createDirectories(folder);
            Files.write(midiFile(id), upload.midi());
            saveAndLoad(id, entry);
        } catch (IOException | RuntimeException e) {
            LOGGER.at(Level.WARNING).withCause(e).log("Could not save the uploaded song %s", id);
            deleteQuietly(jsonFile(id));
            deleteQuietly(midiFile(id));
            throw new SongException("The server couldn't save the song. Its log has the details.");
        }

        LOGGER.at(Level.INFO).log("%s uploaded song %s", uploader, id);
        return new Song(id, entry.name(), uploader);
    }

    /**
     * Changes a song's name. Its ID stays the same, so it keeps playing. The caller checks who is allowed to.
     * Like upload(), never call this on a world's thread.
     */
    @Nonnull
    public synchronized Song rename(@Nonnull String id, @Nonnull String typedName) throws SongException {
        Entry old = require(id);
        Entry renamed = new Entry(checkName(typedName, old.uploader(), id), old.uploader());
        try {
            saveAndLoad(id, renamed);
        } catch (IOException | RuntimeException e) {
            LOGGER.at(Level.WARNING).withCause(e).log("Could not rename song %s", id);
            throw new SongException("The server couldn't save the new name. Its log has the details.");
        }
        LOGGER.at(Level.INFO).log("Renamed song %s", id);
        return new Song(id, renamed.name(), renamed.uploader());
    }

    /** Deletes a song for good. The caller checks who is allowed to. Never call this on a world's thread. */
    public synchronized void delete(@Nonnull String id) throws SongException {
        require(id);
        try {
            // The .json file goes first: a song without one is ignored at startup, so it can never come back.
            Files.deleteIfExists(jsonFile(id));
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).withCause(e).log("Could not delete song %s", id);
            throw new SongException("The server couldn't delete the song. Its log has the details.");
        }
        deleteQuietly(midiFile(id));
        songs.remove(id);
        UploadedMelodies.remove(id);
        LOGGER.at(Level.INFO).log("Deleted song %s", id);
    }

    @Nonnull
    private Entry require(@Nonnull String id) throws SongException {
        Entry entry = songs.get(id);
        if (entry == null) {
            throw new SongException("That song has already been deleted.");
        }
        return entry;
    }

    /** Writes a song's .json file and gives the song to Ymmersive Melodies. Its .midi file must already exist. */
    private void saveAndLoad(@Nonnull String id, @Nonnull Entry entry) throws IOException {
        BsonDocument json = new BsonDocument(NAME_KEY, new BsonString(entry.name()))
            .append(UPLOADER_KEY, new BsonString(entry.uploader().toString()));
        // Written to a spare file first, so a crash halfway can't leave a song with half a .json file.
        Path spare = folder.resolve(id + ".tmp");
        Files.writeString(spare, json.toJson());
        Files.move(spare, jsonFile(id), StandardCopyOption.REPLACE_EXISTING);

        if (!UploadedMelodies.load(modId, List.of(jsonFile(id))).contains(id)) {
            throw new IOException("Ymmersive Melodies did not accept the song");
        }
        songs.put(id, entry);
    }

    /**
     * Tidies a name and makes sure this uploader has no other song called that.
     *
     * @param ownId the song being renamed, which may keep its own name, or null for a new song
     */
    @Nonnull
    private String checkName(@Nonnull String typedName, @Nonnull UUID uploader, @Nullable String ownId)
        throws SongException {
        String name = cleanName(typedName);
        if (name.isEmpty()) {
            throw new SongException("Type a name for the song.");
        }
        boolean taken = songs.entrySet().stream().anyMatch(song -> !song.getKey().equals(ownId)
            && song.getValue().uploader().equals(uploader) && song.getValue().name().equalsIgnoreCase(name));
        if (taken) {
            throw new SongException("There is already an upload called \"" + name + "\". Type a different name.");
        }
        return name;
    }

    @Nonnull
    private Path jsonFile(@Nonnull String id) {
        return folder.resolve(id + ".json");
    }

    @Nonnull
    private Path midiFile(@Nonnull String id) {
        return folder.resolve(id + ".midi");
    }

    /** Removes line breaks and other invisible characters, and shortens very long names. */
    @Nonnull
    private static String cleanName(@Nonnull String name) {
        String clean = name.replaceAll("\\p{C}", "").strip();
        return clean.length() <= MAX_NAME_LENGTH ? clean : clean.substring(0, MAX_NAME_LENGTH).strip();
    }

    private static void deleteQuietly(@Nonnull Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            LOGGER.at(Level.WARNING).withCause(e).log("Could not delete %s", file);
        }
    }
}
