package dev.hytalemodding.menu;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.song.SongException;
import dev.hytalemodding.song.SongLibrary;

import javax.annotation.Nonnull;
import java.util.function.Consumer;
import java.util.logging.Level;

/** Helpers for moving between our pages. */
final class Pages {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    /** A change to the song library. */
    interface Change {
        /** Makes the change and returns the text to show the player afterwards. */
        @Nonnull
        String make() throws SongException;
    }

    private Pages() {
    }

    /** Replaces the page the player has open. */
    static void open(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull CustomUIPage page) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) {
            player.getPageManager().openCustomPage(ref, store, page);
        }
    }

    /** Whether the player still has this page open. */
    static boolean isOpen(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store, @Nonnull CustomUIPage page) {
        Player player = store.getComponent(ref, Player.getComponentType());
        return player != null && player.getPageManager().getCustomPage() == page;
    }

    /**
     * Makes a change to the song library, then shows the song list. If the change fails, the page stays open and
     * showError gets the reason. Saving is slow and has to wait for the worlds, so it runs on its own thread
     * while the game goes on.
     */
    static void saveThenShowSongs(@Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store,
                                  @Nonnull CustomUIPage page, @Nonnull PlayerRef player, @Nonnull SongLibrary library,
                                  @Nonnull Change change, @Nonnull Consumer<String> showError) {
        Thread.ofPlatform().daemon().name("COOP-Support-Melodies songs").start(() -> {
            Runnable answer;
            try {
                String notice = change.make();
                answer = () -> open(ref, store, new SongListPage(player, library, notice));
            } catch (SongException e) {
                answer = () -> showError.accept(e.getMessage());
            } catch (Throwable e) {
                // Without an answer the player's page would stay locked, so even surprises must end in a message.
                LOGGER.at(Level.SEVERE).withCause(e).log("Changing the song library failed");
                answer = () -> showError.accept("Something went wrong. The server's log has the details.");
            }

            // Back to the world's own thread, which is the only one allowed to touch its players.
            Runnable finalAnswer = answer;
            store.getExternalData().getWorld().execute(() -> {
                // The player may have closed the page, changed world or left in the meantime.
                if (ref.isValid() && isOpen(ref, store, page)) {
                    finalAnswer.run();
                }
            });
        });
    }
}
