package dev.hytalemodding.instrument;

import net.conczin.data.Melody;
import net.conczin.data.MelodyAsset;
import net.conczin.data.MidiParser;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Hands uploaded songs to Ymmersive Melodies as if they were built-in songs.
 * Its own uploads only exist in the world they were uploaded in, but built-in songs can be played in every world.
 */
public final class UploadedMelodies {

    private UploadedMelodies() {
    }

    /** Whether Ymmersive Melodies can read this as a MIDI file and finds at least one note to play. */
    public static boolean hasNotes(@Nonnull byte[] midi) {
        return !readNotes(midi).isEmpty();
    }

    /**
     * Finds a song that sounds exactly the same as this MIDI file, among the built-in songs and our uploads.
     * It compares the notes, not the files, so renaming a song or its tracks doesn't hide a copy.
     *
     * @return that song's name, or null if there is none
     */
    @Nullable
    public static String findCopy(@Nonnull byte[] midi) {
        List<List<Melody.Note>> notes = readNotes(midi);
        return MelodyAsset.getAssetStore().getAssetMap().getAssetMap().values().stream()
            .map(MelodyAsset::getMelody)
            .filter(melody -> notesOf(melody.tracks()).equals(notes))
            .map(Melody::name)
            .findFirst().orElse(null);
    }

    /** The notes of each track, or an empty list if this isn't a MIDI file. */
    @Nonnull
    private static List<List<Melody.Note>> readNotes(@Nonnull byte[] midi) {
        try {
            return notesOf(MidiParser.parseMidi(new ByteArrayInputStream(midi)));
        } catch (RuntimeException e) {
            // Ymmersive Melodies throws this for anything it can't read.
            return List.of();
        }
    }

    @Nonnull
    private static List<List<Melody.Note>> notesOf(@Nonnull List<Melody.Track> tracks) {
        return tracks.stream().map(Melody.Track::notes).toList();
    }

    /** Forgets a song. Anyone playing it goes quiet. Hytale pauses every world for a moment while it does this. */
    public static void remove(@Nonnull String id) {
        MelodyAsset.getAssetStore().removeAssets(List.of(id));
    }

    /**
     * Loads songs from their .json files, or loads them again if a file has changed. Each needs a .midi file with the same name next to it.
     * Hytale pauses every world for a moment while it does this.
     *
     * @return the IDs of the songs that loaded, which are their file names without ".json"
     */
    @Nonnull
    public static Set<String> load(@Nonnull String modId, @Nonnull List<Path> jsonFiles) {
        return Set.copyOf(MelodyAsset.getAssetStore().loadAssetsFromPaths(modId, jsonFiles).getLoadedAssets().keySet());
    }
}
