package dev.hytalemodding.aura;

import com.hypixel.hytale.assetstore.AssetExtraInfo;
import com.hypixel.hytale.codec.util.RawJsonReader;
import com.hypixel.hytale.server.core.asset.type.entityeffect.config.EntityEffect;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Sets the strength of the speed buff from our config.
 *
 * Hytale applies movement speed itself, reading the strength from the effect asset, which is sealed inside our .jar.
 * So we replace that asset with a copy that has the configured speed, at startup and when the setting changes.
 */
public final class SpeedBuff {

    public static final String EFFECT_ID = "Support_Speed";

    private SpeedBuff() {
    }

    /**
     * Must run after Hytale has loaded its assets. Hytale sends the change to players who are already online.
     * Don't call it from a world's own thread, because replacing an asset could make that world freeze briefly.
     */
    public static void applyStrength(@Nonnull String packName, double speedMultiplier) {
        EntityEffect original = EntityEffect.getAssetMap().getAsset(EFFECT_ID);
        if (original == null) {
            throw new IllegalStateException("Effect '" + EFFECT_ID + "' is missing from the mod's files");
        }

        if (original.getApplicationEffects() != null
            && original.getApplicationEffects().getHorizontalSpeedMultiplier() == (float) speedMultiplier) {
            return;
        }

        // Locale.ROOT keeps the decimal point a "." on every computer, as JSON requires.
        String json = String.format(Locale.ROOT,
            "{\"ApplicationEffects\": {\"HorizontalSpeedMultiplier\": %f}}", speedMultiplier);
        AssetExtraInfo<String> info =
            new AssetExtraInfo<>(new AssetExtraInfo.Data(EntityEffect.class, EFFECT_ID, null));

        EntityEffect adjusted;
        try {
            // "Inherit" copies everything we don't mention, such as the icon, from the original.
            adjusted = EntityEffect.CODEC.decodeAndInheritJsonAsset(
                RawJsonReader.fromJsonString(json), original, info);
        } catch (IOException e) {
            throw new IllegalStateException("Could not set the speed buff's strength", e);
        }
        EntityEffect.getAssetStore().loadAssets(packName, List.of(adjusted));
    }
}
