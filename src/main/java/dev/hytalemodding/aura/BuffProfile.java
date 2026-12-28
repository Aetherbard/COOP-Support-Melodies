package dev.hytalemodding.aura;

import java.util.List;

/** A set of buffs for an aura to hand out. */
public record BuffProfile(List<Buff> buffs) {

    /**
     * One buff in the profile.
     *
     * @param effectId        the file name, without ".json", of an effect in Server/Entity/Effects
     * @param durationSeconds how long it lasts after each refresh
     */
    public record Buff(String effectId, double durationSeconds) {
    }
}
