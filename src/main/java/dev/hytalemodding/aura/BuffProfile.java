package dev.hytalemodding.aura;

import java.util.List;

/**
 * A named set of buffs for an aura to hand out.
 * Each ID is the file name, without ".json", of an effect in Server/Entity/Effects.
 * The strength of each buff is set in that file, because Hytale reads it from there.
 */
public record BuffProfile(List<String> effectIds) {
}
