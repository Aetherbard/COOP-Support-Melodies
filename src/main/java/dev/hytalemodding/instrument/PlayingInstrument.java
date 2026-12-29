package dev.hytalemodding.instrument;

import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;

/**
 * A marker attached to a player while they are playing an instrument.
 * It lives on the player, so Hytale discards it when they leave and we have no player list to clean up.
 */
public class PlayingInstrument implements Component<EntityStore> {

    /** Seconds since this musician's aura last pulsed. */
    float secondsSincePulse;

    /** Seconds since the music was first found silent, or -1 while it plays. */
    float secondsSilent = -1f;

    @Override
    public Component<EntityStore> clone() {
        PlayingInstrument copy = new PlayingInstrument();
        copy.secondsSincePulse = secondsSincePulse;
        copy.secondsSilent = secondsSilent;
        return copy;
    }
}
