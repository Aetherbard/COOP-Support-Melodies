package dev.hytalemodding.aura;

import com.hypixel.hytale.component.ComponentAccessor;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.OverlapBehavior;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.config.CoopSupportMelodiesConfig;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Hands a profile's buffs to every player near a musician.
 * It knows nothing about instruments, so anything can trigger it.
 *
 * Buffs are short and get refreshed by each pulse. When the pulses stop, they run out on their own,
 * so there is never anything to remove by hand.
 */
public class AuraManager {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private final CoopSupportMelodiesConfig config;

    /** Missing effects we have already reported, so the log isn't flooded. Shared by all worlds. */
    private final Set<String> reportedMissing = ConcurrentHashMap.newKeySet();

    public AuraManager(@Nonnull CoopSupportMelodiesConfig config) {
        this.config = config;
    }

    /** Applies the profile once to everyone in range. Must be called on the musician's world thread. */
    public void pulse(@Nonnull Ref<EntityStore> musician, @Nonnull BuffProfile profile,
                      @Nonnull ComponentAccessor<EntityStore> accessor) {
        TransformComponent transform = accessor.getComponent(musician, TransformComponent.getComponentType());
        if (transform == null) {
            return;
        }

        // Hytale keeps players indexed by position, so we don't have to measure the distance to each one.
        List<Ref<EntityStore>> nearby = new ArrayList<>();
        accessor.getResource(EntityModule.get().getPlayerSpatialResourceType())
            .getSpatialStructure()
            .collect(transform.getPosition(), config.aura.radiusBlocks, nearby);

        for (BuffProfile.Buff buff : profile.buffs()) {
            String effectId = buff.effectId();
            EntityEffect effect = EntityEffect.getAssetMap().getAsset(effectId);
            if (effect == null) {
                if (reportedMissing.add(effectId)) {
                    LOGGER.at(Level.WARNING).log("Buff effect '%s' was not found", effectId);
                }
                continue;
            }

            for (Ref<EntityStore> target : nearby) {
                if (!config.aura.affectsMusician && target.equals(musician)) {
                    continue;
                }

                EffectControllerComponent effects =
                    accessor.getComponent(target, EffectControllerComponent.getComponentType());
                if (effects != null) {
                    // Check before adding: a refresh of a buff they already have isn't worth reporting.
                    boolean alreadyHadIt = effects.hasEffect(effect);

                    // OVERWRITE restarts the timer instead of adding the new time on top of the old.
                    boolean applied = effects.addEffect(target, effect, (float) buff.durationSeconds(),
                        OverlapBehavior.OVERWRITE, accessor);

                    if (applied && !alreadyHadIt && config.messages.showBuffGained) {
                        reportBuffGained(musician, target, effectId, accessor);
                    }
                }
            }
        }
    }

    /** Testing aid: tells the server console and the musician who just picked up a buff. */
    private void reportBuffGained(@Nonnull Ref<EntityStore> musician, @Nonnull Ref<EntityStore> target,
                                  @Nonnull String effectId, @Nonnull ComponentAccessor<EntityStore> accessor) {
        PlayerRef musicianPlayer = accessor.getComponent(musician, PlayerRef.getComponentType());
        PlayerRef targetPlayer = accessor.getComponent(target, PlayerRef.getComponentType());
        if (musicianPlayer == null || targetPlayer == null) {
            return;
        }

        String text = targetPlayer.getUsername() + " gained " + effectId
            + " from " + musicianPlayer.getUsername();
        LOGGER.at(Level.INFO).log("%s", text);
        musicianPlayer.sendMessage(Message.raw("[COOP-Support-Melodies] " + text));
    }
}
