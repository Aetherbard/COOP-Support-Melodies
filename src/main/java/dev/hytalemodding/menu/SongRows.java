package dev.hytalemodding.menu;

import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import dev.hytalemodding.song.Song;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/** Fills a list on a page with songs, under the headings "Uploaded songs" and "Built-in songs". */
final class SongRows {

    private static final String HEADING = "Pages/COOP-Support-Melodies/SongHeading.ui";

    private SongRows() {
    }

    /**
     * Adds the songs to the end of the list. Clear the list first to replace what was there.
     *
     * @param list    the list on the page, such as "#Songs"
     * @param firstRow how many rows the list has already
     * @param rowFile the .ui file for one song
     * @param songs   all songs, uploads first
     * @param search  only songs with this in their name are shown. Must be in small letters
     * @param setUp   fills in one row. It gets the row's selector and its song
     * @return where each visible song is in the list
     */
    @Nonnull
    static Map<String, Integer> fill(@Nonnull UICommandBuilder ui, @Nonnull String list, int firstRow, @Nonnull String rowFile,
                                     @Nonnull List<Song> songs, @Nonnull String search,
                                     @Nonnull BiConsumer<String, Song> setUp) {
        Map<String, Integer> rowOfSong = new HashMap<>();
        int row = firstRow;
        Boolean section = null;
        for (Song song : songs) {
            if (!song.name().toLowerCase(Locale.ROOT).contains(search)) {
                continue;
            }
            // The songs arrive sorted, so a heading is needed whenever the kind of song changes.
            if (section == null || section != song.builtIn()) {
                section = song.builtIn();
                addHeading(ui, list, row++, section ? "Built-in songs" : "Uploaded songs");
            }
            ui.append(list, rowFile);
            setUp.accept(list + "[" + row + "]", song);
            rowOfSong.put(song.id(), row++);
        }
        if (row == 0) {
            addHeading(ui, list, row, "No songs found");
        }
        return rowOfSong;
    }

    static void addHeading(@Nonnull UICommandBuilder ui, @Nonnull String list, int row, @Nonnull String text) {
        ui.append(list, HEADING);
        ui.set(list + "[" + row + "] #Heading.Text", text);
    }
}
