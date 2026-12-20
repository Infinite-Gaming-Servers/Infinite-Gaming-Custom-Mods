package com.infinitegamingservers.prism;

import java.lang.reflect.Method;
import net.minecraft.world.entity.Mob;

final class PokemonCleanup {
    private Method pokemon;
    private Method wild;
    private Method battling;
    private Method busy;
    private Method tethering;
    private boolean warned;

    boolean isIdleWild(Mob mob) {
        try {
            if (pokemon == null) {
                Class<?> type = mob.getClass();
                Method getter = type.getMethod("getPokemon");
                wild = getter.getReturnType().getMethod("isWild");
                battling = type.getMethod("isBattling");
                busy = type.getMethod("isBusy");
                tethering = type.getMethod("getTethering");
                pokemon = getter;
            }
            return Boolean.TRUE.equals(wild.invoke(pokemon.invoke(mob)))
                && Boolean.FALSE.equals(battling.invoke(mob)) && Boolean.FALSE.equals(busy.invoke(mob))
                && tethering.invoke(mob) == null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            if (!warned) {
                Prism.LOG.warn("ClearLag could not verify Cobblemon ownership and activity. Pokémon will be kept.", error);
                warned = true;
            }
            return false;
        }
    }
}
