package dev.hytalemodding.instrument;

import net.conczin.data.MelodyAsset;
import net.conczin.data.MidiParser;

import javax.annotation.Nonnull;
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
        try {
            return !MidiParser.parseMidi(new ByteArrayInputStream(midi)).isEmpty();
        } catch (RuntimeException e) {
            // It throws this for anything it can't read.
            return false;
        }
    }

    /**
     * Loads songs from their .json files. Each needs a .midi file with the same name next to it.
     * Hytale pauses every world for a moment while it does this.
     *
     * @return the IDs of the songs that loaded, which are their file names without ".json"
     */
    @Nonnull
    public static Set<String> load(@Nonnull String modId, @Nonnull List<Path> jsonFiles) {
        return Set.copyOf(MelodyAsset.getAssetStore().loadAssetsFromPaths(modId, jsonFiles).getLoadedAssets().keySet());
    }
}
