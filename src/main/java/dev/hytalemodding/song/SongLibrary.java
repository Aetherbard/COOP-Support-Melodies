package dev.hytalemodding.song;

import com.hypixel.hytale.logger.HytaleLogger;
import dev.hytalemodding.instrument.UploadedMelodies;
import org.bson.BsonDocument;
import org.bson.BsonString;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

    private record Entry(@Nonnull String name, @Nonnull String uploader) {
    }

    public SongLibrary(@Nonnull Path modFolder, @Nonnull String modId) {
        this.folder = modFolder.resolve("songs");
        this.modId = modId;
    }

    /** The IDs of all uploaded songs. */
    @Nonnull
    public Set<String> ids() {
        return Set.copyOf(songs.keySet());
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
                    Entry entry = new Entry(json.getString(NAME_KEY).getValue(), json.getString(UPLOADER_KEY).getValue());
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
        throws UploadException {
        SongUpload upload = SongUpload.read(pasted, MAX_MIDI_BYTES);
        if (!UploadedMelodies.hasNotes(upload.midi())) {
            throw new UploadException("That file isn't a MIDI song, or it has no notes in it.");
        }
        String copy = UploadedMelodies.findCopy(upload.midi());
        if (copy != null) {
            throw new UploadException("This song is already in the list, as \"" + copy + "\".");
        }

        String name = cleanName(typedName.isBlank() ? upload.fileName() : typedName);
        if (name.isEmpty()) {
            throw new UploadException("Type a name for the song.");
        }
        String owner = uploader.toString();
        if (songs.values().stream().anyMatch(song -> song.uploader().equals(owner) && song.name().equalsIgnoreCase(name))) {
            throw new UploadException("You already uploaded \"" + name + "\". Type a different name.");
        }

        // Capital letters only, because Hytale logs a warning about IDs with small letters after a "_".
        String id = "Coop_Song_" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        Path jsonFile = folder.resolve(id + ".json");
        BsonDocument json = new BsonDocument(NAME_KEY, new BsonString(name))
            .append(UPLOADER_KEY, new BsonString(owner));
        try {
            Files.createDirectories(folder);
            Files.write(midiFile(id), upload.midi());
            Files.writeString(jsonFile, json.toJson());
            if (!UploadedMelodies.load(modId, List.of(jsonFile)).contains(id)) {
                throw new IOException("Ymmersive Melodies did not accept the song");
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.at(Level.WARNING).withCause(e).log("Could not save the uploaded song %s", id);
            deleteQuietly(jsonFile);
            deleteQuietly(midiFile(id));
            throw new UploadException("The server couldn't save the song. Its log has the details.");
        }

        songs.put(id, new Entry(name, owner));
        LOGGER.at(Level.INFO).log("%s uploaded song %s", owner, id);
        return new Song(id, name, false);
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
