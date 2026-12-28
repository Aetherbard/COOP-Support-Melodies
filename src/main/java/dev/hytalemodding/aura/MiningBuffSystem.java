package dev.hytalemodding.aura;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.config.CoopSupportMelodiesConfig;

import javax.annotation.Nonnull;

/**
 * Makes the mining buff do something. Hytale has no mining speed stat, so instead
 * each hit on a block does more damage and the block breaks in fewer swings.
 *
 * Hytale calls this for every block hit, with the miner as the entity.
 */
public class MiningBuffSystem extends EntityEventSystem<EntityStore, DamageBlockEvent> {

    /** The effect that switches this boost on: Server/Entity/Effects/COOP-Support-Melodies/Support_Mining.json. */
    public static final String EFFECT_ID = "Support_Mining";

    private final CoopSupportMelodiesConfig config;

    public MiningBuffSystem(@Nonnull CoopSupportMelodiesConfig config) {
        super(DamageBlockEvent.class);
        this.config = config;
    }

    /** Only entities that can carry effects are worth checking. */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return EffectControllerComponent.getComponentType();
    }

    @Override
    public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                       @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull DamageBlockEvent event) {
        EffectControllerComponent effects = chunk.getComponent(index, EffectControllerComponent.getComponentType());
        EntityEffect miningEffect = EntityEffect.getAssetMap().getAsset(EFFECT_ID);
        if (effects != null && miningEffect != null && effects.hasEffect(miningEffect)) {
            event.setDamage((float) (event.getDamage() * config.miningBuff.blockDamageMultiplier));
        }
    }
}
