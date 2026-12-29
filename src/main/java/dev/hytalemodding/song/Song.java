package dev.hytalemodding.song;

import javax.annotation.Nonnull;

/**
 * One song a player can pick.
 *
 * @param id      how Ymmersive Melodies finds the song when it plays
 * @param name    what players see
 * @param builtIn true if it came with a mod, false if a player uploaded it
 */
public record Song(@Nonnull String id, @Nonnull String name, boolean builtIn) {
}
