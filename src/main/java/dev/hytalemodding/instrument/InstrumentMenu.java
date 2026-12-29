package dev.hytalemodding.instrument;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.server.OpenCustomUIInteraction;
import com.hypixel.hytale.server.core.plugin.PluginBase;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

import javax.annotation.Nonnull;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * Makes right-clicking an instrument open our page instead of Ymmersive Melodies' song list.
 *
 * Every instrument asks Hytale to open the page with the ID below. Hytale keeps a table of page IDs, and adding
 * an ID again replaces the old entry. Our mod depends on Ymmersive Melodies, so it is always set up second and wins.
 */
public final class InstrumentMenu {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final String YMMERSIVE_PAGE_ID = "Ymmersive_Melodies_Selection";

    private InstrumentMenu() {
    }

    /**
     * Call this from the plugin's setup(), before Hytale reads the item files.
     *
     * @param pageFactory creates our page for the player who right-clicked
     */
    public static void replaceRightClickPage(@Nonnull PluginBase plugin,
                                             @Nonnull Function<PlayerRef, CustomUIPage> pageFactory) {
        // Hytale runs this codec once for each instrument's item file.
        BuilderCodec<Opener> codec = BuilderCodec.builder(Opener.class, () -> new Opener(pageFactory))
            .append(new KeyedCodec<>("Instrument", Codec.STRING), (opener, value) -> {
                opener.instrument = value;
                LOGGER.at(Level.FINE).log("Right-clicking the %s opens our page", value);
            }, opener -> opener.instrument).add()
            .build();
        plugin.getCodecRegistry(OpenCustomUIInteraction.PAGE_CODEC).register(YMMERSIVE_PAGE_ID, Opener.class, codec);
    }

    /** What Hytale runs when a player right-clicks an instrument. */
    private static class Opener implements OpenCustomUIInteraction.CustomPageSupplier {
        private final Function<PlayerRef, CustomUIPage> pageFactory;
        private String instrument = "";

        private Opener(@Nonnull Function<PlayerRef, CustomUIPage> pageFactory) {
            this.pageFactory = pageFactory;
        }

        @Override
        public CustomUIPage tryCreate(Ref<EntityStore> ref, ComponentAccessor<EntityStore> componentAccessor,
                                      @Nonnull PlayerRef playerRef, InteractionContext context) {
            return pageFactory.apply(playerRef);
        }
    }
}
