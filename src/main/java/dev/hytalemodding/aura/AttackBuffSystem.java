package dev.hytalemodding.aura;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.SystemGroup;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;
import com.hypixel.hytale.server.core.entity.effect.EffectControllerComponent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageCause;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.hytalemodding.config.CoopSupportMelodiesConfig;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;

/**
 * Makes the attack buff do something: a buffed attacker deals more damage.
 *
 * Hytale calls this whenever anything takes damage. The entity it passes in is the victim,
 * so we look up the attacker to see whether they have the buff.
 */
public class AttackBuffSystem extends DamageEventSystem {

    /** The effect that switches this boost on: Server/Entity/Effects/COOP-Support-Melodies/Support_Attack.json. */
    public static final String EFFECT_ID = "Support_Attack";

    /** The kinds of damage that get boosted. Each includes its sub-types, such as slashing under physical. */
    private static final List<String> BOOSTED_CAUSES = List.of("Physical", "Projectile", "Elemental");

    private final CoopSupportMelodiesConfig config;

    public AttackBuffSystem(@Nonnull CoopSupportMelodiesConfig config) {
        this.config = config;
    }

    /** The "filter" stage is where Hytale adjusts damage before it is taken off the victim's health. */
    @Nullable
    @Override
    public SystemGroup<EntityStore> getGroup() {
        return DamageModule.get().getFilterDamageGroup();
    }

    /** Any victim counts. */
    @Nonnull
    @Override
    public Query<EntityStore> getQuery() {
        return Query.any();
    }

    @Override
    public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                       @Nonnull CommandBuffer<EntityStore> commandBuffer, @Nonnull Damage damage) {
        // Damage from falling, drowning and so on has no attacker. Arrows count as coming from the shooter.
        if (!(damage.getSource() instanceof Damage.EntitySource source)) {
            return;
        }
        Ref<EntityStore> attacker = source.getRef();
        if (!attacker.isValid()) {
            return;
        }

        EffectControllerComponent effects =
            commandBuffer.getComponent(attacker, EffectControllerComponent.getComponentType());
        EntityEffect attackEffect = EntityEffect.getAssetMap().getAsset(EFFECT_ID);
        if (effects == null || attackEffect == null || !effects.hasEffect(attackEffect)) {
            return;
        }

        if (isBoosted(damage)) {
            damage.setAmount((float) (damage.getAmount() * config.attackBuff.damageMultiplier));
        }
    }

    private static boolean isBoosted(@Nonnull Damage damage) {
        DamageCause cause = DamageCause.getAssetMap().getAsset(damage.getDamageCauseIndex());
        if (cause == null) {
            return false;
        }
        for (String name : BOOSTED_CAUSES) {
            DamageCause boosted = DamageCause.getAssetMap().getAsset(name);
            if (boosted != null && cause.isOrInherits(boosted)) {
                return true;
            }
        }
        return false;
    }
}
