package dev.hytalemodding.menu;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.instrument.InstrumentSongs;
import dev.hytalemodding.song.Song;
import dev.hytalemodding.song.SongLibrary;
import dev.hytalemodding.song.SongPermissions;

import javax.annotation.Nonnull;

/** Where a player renames or deletes one song. */
public class EditSongPage extends InteractiveCustomUIPage<EditSongPage.Input> {

    private final SongLibrary library;
    private final Song song;

    public EditSongPage(@Nonnull PlayerRef player, @Nonnull SongLibrary library, @Nonnull Song song) {
        super(player, CustomPageLifetime.CanDismiss, Input.CODEC);
        this.library = library;
        this.song = song;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder ui,
                      @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        ui.append("Pages/COOP-Support-Melodies/EditSong.ui");
        ui.set("#Song.Text", song.name());
        ui.set("#Name.Value", song.name());
        if (!isInLibrary()) {
            // Ymmersive Melodies uses the name as part of the song's ID, so a new name would break the song.
            ui.set("#Rename.Visible", false);
            ui.set("#Status.Text", "This song was uploaded through Ymmersive Melodies' own menu, so it can't be renamed.");
        }

        // "@" asks the game to send what is typed in the box.
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Save",
            EventData.of("Action", "Save").append("@Name", "#Name.Value"));
        for (String button : new String[]{"Delete", "Keep", "ConfirmDelete"}) {
            events.addEventBinding(CustomUIEventBindingType.Activating, "#" + button, EventData.of("Action", button));
        }
    }

    /** The game locks the page after a click until we answer, so every case must end in a page or an update. */
    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Input input) {
        switch (input.action) {
            case "Save" -> {
                if (!isInLibrary()) {
                    showError("This song can't be renamed.");
                } else if (checkAllowed()) {
                    Pages.saveThenShowSongs(ref, store, this, playerRef, library,
                        () -> "Renamed to: " + library.rename(song.id(), input.name).name(), this::showError);
                }
            }
            case "Delete" -> askToConfirm(true);
            case "ConfirmDelete" -> {
                if (checkAllowed()) {
                    delete(ref, store);
                }
            }
            default -> askToConfirm(false);
        }
    }

    private void delete(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        String notice = "Deleted: " + song.name();
        if (isInLibrary()) {
            Pages.saveThenShowSongs(ref, store, this, playerRef, library, () -> {
                library.delete(song.id());
                return notice;
            }, this::showError);
        } else {
            InstrumentSongs.deleteOldUpload(store, song);
            Pages.open(ref, store, new SongListPage(playerRef, library, notice));
        }
    }

    /** Checked at every change, not only when the page opens, because operators can lose their rights meanwhile. */
    private boolean checkAllowed() {
        boolean allowed = SongPermissions.mayEdit(playerRef.getUuid(), song);
        if (!allowed) {
            showError(SongPermissions.NOT_ALLOWED);
        }
        return allowed;
    }

    /** False for songs from Ymmersive Melodies' own upload menu. Their IDs contain a ":", and ours never do. */
    private boolean isInLibrary() {
        return !song.id().contains(":");
    }

    private void askToConfirm(boolean confirming) {
        sendUpdate(new UICommandBuilder()
            .set("#Edit.Visible", !confirming)
            .set("#Confirm.Visible", confirming)
            .set("#Status.Text", ""), false);
    }

    private void showError(@Nonnull String text) {
        sendUpdate(new UICommandBuilder().set("#Status.Text", text), false);
    }

    /** What the player's game sends us when they press a button. */
    public static class Input {
        static final BuilderCodec<Input> CODEC = BuilderCodec.builder(Input.class, Input::new)
            .append(new KeyedCodec<>("Action", Codec.STRING), (input, value) -> input.action = value, input -> input.action).add()
            .append(new KeyedCodec<>("@Name", Codec.STRING), (input, value) -> input.name = value, input -> input.name).add()
            .build();

        private String action = "";
        private String name = "";
    }
}
