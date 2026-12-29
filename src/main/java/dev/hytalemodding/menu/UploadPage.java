package dev.hytalemodding.menu;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.song.Song;
import dev.hytalemodding.song.SongLibrary;
import dev.hytalemodding.song.UploadException;

import javax.annotation.Nonnull;
import java.util.logging.Level;

/**
 * Where a player pastes a song. A server can't read files on a player's PC, so our web page turns the MIDI file
 * into text and the player pastes that here.
 */
public class UploadPage extends InteractiveCustomUIPage<UploadPage.Input> {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final String WEB_PAGE = "https://aetherbard.github.io/COOP-Support-Melodies/";

    private final SongLibrary library;

    public UploadPage(@Nonnull PlayerRef player, @Nonnull SongLibrary library) {
        super(player, CustomPageLifetime.CanDismiss, Input.CODEC);
        this.library = library;
    }

    @Override
    public void build(@Nonnull Ref<EntityStore> ref, @Nonnull UICommandBuilder ui,
                      @Nonnull UIEventBuilder events, @Nonnull Store<EntityStore> store) {
        ui.append("Pages/COOP-Support-Melodies/Upload.ui");
        events.addEventBinding(CustomUIEventBindingType.Activating, "#SendLink", EventData.of("Action", "SendLink"));
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Back", EventData.of("Action", "Back"));
        // "@" asks the game to send what is typed in a box.
        events.addEventBinding(CustomUIEventBindingType.Activating, "#Upload",
            EventData.of("Action", "Upload").append("@Name", "#Name.Value").append("@Text", "#Text.Value"));
    }

    /** The game locks the page after a click until we answer, so every case must end in a page or an update. */
    @Override
    public void handleDataEvent(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull Input input) {
        switch (input.action) {
            case "SendLink" -> {
                // Links can't be clicked inside a page, only in chat.
                playerRef.sendMessage(Message.join(
                    Message.raw("[COOP-Support-Melodies] Upload page: "),
                    Message.raw(WEB_PAGE).link(WEB_PAGE).color("#66aaff")));
                showStatus("Sent. Close this menu, open chat and click the link.");
            }
            case "Upload" -> upload(ref, store, input.name, input.text);
            default -> Pages.open(ref, store, new SongListPage(playerRef, library));
        }
    }

    /** Saving a song is slow and has to wait for the worlds, so it runs on its own thread while the game goes on. */
    private void upload(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                        @Nonnull String name, @Nonnull String text) {
        Thread.ofPlatform().daemon().name("COOP-Support-Melodies upload").start(() -> {
            String error;
            Song song = null;
            try {
                song = library.upload(playerRef.getUuid(), name, text);
                error = null;
            } catch (UploadException e) {
                error = e.getMessage();
            } catch (Throwable e) {
                // Without an answer the player's page would stay locked, so even surprises must end in a message.
                LOGGER.at(Level.SEVERE).withCause(e).log("Upload failed");
                error = "Something went wrong. The server's log has the details.";
            }
            answer(ref, store, song, error);
        });
    }

    /** Goes back to the world's own thread, which is the only one allowed to touch its players. */
    private void answer(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, Song song, String error) {
        store.getExternalData().getWorld().execute(() -> {
            // The player may have closed the page, changed world or left in the meantime.
            if (!ref.isValid() || !Pages.isOpen(ref, store, this)) {
                return;
            }
            if (song != null) {
                Pages.open(ref, store, new SongListPage(playerRef, library, "Uploaded: " + song.name()));
            } else {
                showStatus(error);
            }
        });
    }

    private void showStatus(@Nonnull String text) {
        sendUpdate(new UICommandBuilder().set("#Status.Text", text), false);
    }

    /** What the player's game sends us when they press a button. */
    public static class Input {
        static final BuilderCodec<Input> CODEC = BuilderCodec.builder(Input.class, Input::new)
            .append(new KeyedCodec<>("Action", Codec.STRING), (input, value) -> input.action = value, input -> input.action).add()
            .append(new KeyedCodec<>("@Name", Codec.STRING), (input, value) -> input.name = value, input -> input.name).add()
            .append(new KeyedCodec<>("@Text", Codec.STRING), (input, value) -> input.text = value, input -> input.text).add()
            .build();

        private String action = "";
        private String name = "";
        private String text = "";
    }
}
