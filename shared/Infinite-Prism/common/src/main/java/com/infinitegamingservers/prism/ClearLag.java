package com.infinitegamingservers.prism;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;

final class ClearLag {
    private static final int BATCH = 256;
    private static final int COUNTDOWN_TICKS = 100;
    private final MinecraftServer server;
    private final Path path;
    private final boolean neoPlushiesLoaded;
    private final PokemonCleanup pokemon = new PokemonCleanup();
    private CleanupConfig config;
    private int remaining;
    private Job job;
    private boolean reloading;
    private int manualCountdown;
    private CommandSourceStack manualSource;

    ClearLag(MinecraftServer server, Path configDirectory, boolean neoPlushiesLoaded) {
        this.server = server;
        this.neoPlushiesLoaded = neoPlushiesLoaded;
        this.path = configDirectory.resolve("infinite-prism-clearlag.properties");
    }

    int reload(CommandSourceStack source) {
        if (reloading || job != null || manualCountdown > 0) return say(source, "ClearLag is busy. Try again once the job finishes.");
        reloading = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return CleanupConfig.read(path);
            } catch (IOException | IllegalArgumentException error) {
                throw new java.util.concurrent.CompletionException(error);
            }
        }).whenComplete((loaded, error) -> server.execute(() -> {
            reloading = false;
            if (error != null) {
                Prism.LOG.warn("Could not load ClearLag settings", error.getCause());
                tell(source, "ClearLag settings could not be loaded. See the server log.");
                return;
            }
            config = loaded;
            remaining = config.interval();
            tell(source, "ClearLag settings loaded. Automatic cleanup is " + (config.automatic() ? "on." : "off."));
        }));
        return 1;
    }

    void tick() {
        if (job != null) {
            step();
        } else if (manualCountdown > 0) {
            if (--manualCountdown == 0) {
                CommandSourceStack source = manualSource;
                manualSource = null;
                scan(source, false);
            } else if (manualCountdown % 20 == 0) {
                announce(manualCountdown);
            }
        } else if (config != null && config.automatic() && !reloading) {
            remaining--;
            if (remaining > 0 && (remaining == config.warning()
                    || remaining <= COUNTDOWN_TICKS && remaining % 20 == 0)) {
                announce(remaining);
            }
            if (remaining <= 0) scan(null, false);
        }
    }

    private void announce(int ticks) {
        int seconds = ticks / 20;
        tell(null, "ClearLag: Clearing eligible entities in " + seconds + (seconds == 1 ? " second." : " seconds."));
    }

    int start(CommandSourceStack source, boolean preview) {
        if (config == null || reloading) return say(source, "ClearLag settings are unavailable or loading.");
        if (job != null || manualCountdown > 0) return say(source, "A ClearLag job is already in progress.");
        if (preview) {
            scan(source, true);
        } else {
            manualSource = source;
            manualCountdown = COUNTDOWN_TICKS;
            announce(manualCountdown);
            say(source, "ClearLag cleanup scheduled in 5 seconds.");
        }
        return 1;
    }

    private void scan(CommandSourceStack source, boolean preview) {
        Job next = new Job(source, preview);
        for (ServerLevel level : server.getAllLevels()) {
            if (CleanupConfig.matches(config.excludedDimensions(), level.dimension().location().toString())) continue;
            for (Entity entity : level.getAllEntities()) {
                if (eligible(entity)) next.candidates.add(new Candidate(level, entity));
            }
        }
        job = next;
        step();
    }

    private boolean eligible(Entity entity) {
        if (entity.isRemoved() || entity.hasCustomName() || entity.isPassenger() || entity.isVehicle()) return false;
        if (entity instanceof ItemEntity item) {
            return config.clearItems() && item.getAge() >= config.itemAge() && !item.hasPickUpDelay()
                && (config.clearCustomItemDrops() || !CleanupItemData.isCustomized(item.getItem()))
                && !CleanupConfig.matches(config.excludedItems(), BlockSnapshots.itemId(item.getItem()));
        }
        if (!(entity instanceof Mob mob) || !config.clearMobs() || !mob.isAlive()
                || mob.tickCount < config.mobAge() || mob.isPersistenceRequired() || mob.requiresCustomPersistence()
                || mob.isLeashed() || mob instanceof TamableAnimal animal && animal.isTame()) return false;
        String id = BlockSnapshots.typeId(mob);
        if (id.equals("minecraft:wither") || id.equals("minecraft:ender_dragon")
                || !CleanupConfig.matches(config.mobTypes(), id) || CleanupConfig.matches(config.excludedMobs(), id)) {
            return false;
        }
        if (!id.startsWith("cobblemon:")) return true;
        return id.equals("cobblemon:pokemon") && config.clearWildPokemon()
            && (!neoPlushiesLoaded || config.allowPokemonCleanupWithNeoPlushies())
            && pokemon.isIdleWild(mob);
    }

    private void step() {
        for (int examined = 0; examined < BATCH && !job.candidates.isEmpty(); examined++) {
            Candidate candidate = job.candidates.removeFirst();
            Entity entity = candidate.entity();
            if (candidate.level().getEntity(entity.getId()) != entity || !eligible(entity)) continue;
            if (entity instanceof ItemEntity item) {
                job.items++;
                job.units += item.getItem().getCount();
            } else {
                job.mobs++;
            }
            if (!job.preview) entity.discard();
        }
        if (job.candidates.isEmpty()) {
            tell(job.source, (job.preview ? "ClearLag preview: " : "ClearLag removed: ") + job.items
                + " dropped stacks (" + job.units + " items) and " + job.mobs + " mobs.");
            if (!job.preview) remaining = config.interval();
            job = null;
        }
    }

    int cancel(CommandSourceStack source) {
        if (config == null) return say(source, "ClearLag settings are unavailable.");
        if (manualCountdown > 0 || config.automatic() && remaining <= COUNTDOWN_TICKS) {
            tell(null, "ClearLag cleanup cancelled.");
        }
        manualCountdown = 0;
        manualSource = null;
        String message = job == null ? "ClearLag timer reset." :
            "ClearLag stopped after processing " + job.items + " dropped stacks and " + job.mobs + " mobs.";
        job = null;
        remaining = config.interval();
        return say(source, message);
    }

    String status() {
        if (config == null) return "ClearLag settings are unavailable.";
        if (manualCountdown > 0) return "Manual ClearLag runs in " + (manualCountdown + 19) / 20 + " seconds.";
        if (job != null) return "ClearLag has " + job.candidates.size() + " candidates remaining.";
        return config.automatic() ? "ClearLag next runs in " + (remaining + 19) / 20 + " seconds."
            : "Automatic ClearLag is off.";
    }

    int say(CommandSourceStack source, String message) {
        tell(source, message);
        return 1;
    }

    private void tell(CommandSourceStack source, String message) {
        Component component = Component.literal(message);
        if (source == null) server.getPlayerList().broadcastSystemMessage(component, false);
        else source.sendSystemMessage(component);
    }

    private record Candidate(ServerLevel level, Entity entity) {}

    private static final class Job {
        final CommandSourceStack source;
        final boolean preview;
        final Deque<Candidate> candidates = new ArrayDeque<>();
        int items;
        long units;
        int mobs;

        Job(CommandSourceStack source, boolean preview) {
            this.source = source;
            this.preview = preview;
        }
    }
}
