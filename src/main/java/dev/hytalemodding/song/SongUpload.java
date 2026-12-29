package dev.hytalemodding.song;

import javax.annotation.Nonnull;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.GZIPInputStream;

/**
 * A MIDI file unpacked from the text that a player pasted.
 *
 * Our web page (docs/index.html) makes that text, so the two must always agree on its format:
 * "CSM1:", the file's name written like part of a web address, ":", then the MIDI file compressed with gzip and
 * written as base64, which turns any data into plain letters and digits.
 * If the format ever changes, raise the number so that old text is recognised.
 */
public record SongUpload(@Nonnull String fileName, @Nonnull byte[] midi) {

    private static final String FORMAT = "CSM1";

    /**
     * Never trusts the text, because anyone can type anything into the box.
     *
     * @param maxMidiBytes the largest MIDI file allowed, measured after unpacking
     */
    @Nonnull
    public static SongUpload read(@Nonnull String pasted, long maxMidiBytes) throws UploadException {
        // Some programs add line breaks to long text when it is copied through them.
        String[] parts = pasted.replaceAll("\\s", "").split(":", 3);
        if (parts.length < 3 || !parts[0].equals(FORMAT)) {
            throw new UploadException(pasted.isBlank()
                ? "Paste the text from the web page into the box first."
                : "That text isn't from the upload page. Press Copy there, then paste it here.");
        }
        try {
            String fileName = URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            byte[] compressed = Base64.getDecoder().decode(parts[2]);
            return new SongUpload(fileName, unpack(compressed, maxMidiBytes));
        } catch (IOException | IllegalArgumentException e) {
            // Gzip data ends with its own checksum, so missing or changed text always ends up here.
            throw new UploadException("Part of the text is missing. Press Copy on the web page and paste it again.");
        }
    }

    /** Stops as soon as the limit is passed, because a tiny compressed file can unpack to a gigantic one. */
    @Nonnull
    private static byte[] unpack(@Nonnull byte[] compressed, long maxBytes) throws IOException, UploadException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            int limit = (int) Math.min(maxBytes, Integer.MAX_VALUE - 1);
            // Asking for one byte too many is how we notice that a file is over the limit.
            byte[] midi = in.readNBytes(limit + 1);
            if (midi.length > limit) {
                throw new UploadException("That MIDI file is too big. This server allows up to " + limit / 1000 + " KB.");
            }
            return midi;
        }
    }
}
