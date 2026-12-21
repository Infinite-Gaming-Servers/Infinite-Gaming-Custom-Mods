/*
 * This file is part of the Trailhome port of HuskHomes.
 * Licensed under the Apache License, Version 2.0.
 * Based on the Apache-2.0 HuskHomes FabricCommand by William278 and contributors.
 */
package net.william278.huskhomes.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.william278.huskhomes.user.CommandUser;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.function.Function;

/**
 * NeoForge 1.21.1 command-registration seam. The runtime owns source resolution
 * and permission integration; an unresolved source never becomes a console.
 */
public final class NeoForgeCommonCommandAdapter {
    private static final String ARGUMENTS = "input";

    private final Function<CommandSourceStack,CommandUser> sourceUsers;

    public NeoForgeCommonCommandAdapter(Function<CommandSourceStack,CommandUser> sourceUsers) {
        this.sourceUsers = Objects.requireNonNull(sourceUsers);
    }

    public void register(RegisterCommandsEvent event, Collection<? extends Command> commands) {
        register(event.getDispatcher(), commands);
    }

    // Kept as a separate entry for Brigadier compatibility tests.
    void register(CommandDispatcher<CommandSourceStack> dispatcher, Collection<? extends Command> commands) {
        for (Command command : commands) {
            var aliases = new LinkedHashSet<>(command.getAliases());
            aliases.add(command.getName());
            for (String alias : aliases) {
                if (!alias.matches("[a-z0-9_-]+")) {
                    throw new IllegalArgumentException("Invalid HuskHomes command alias");
                }
                registerLiteral(dispatcher, "huskhomes:" + alias, command);
                registerLiteral(dispatcher, alias, command);
            }
        }
    }

    private void registerLiteral(CommandDispatcher<CommandSourceStack> dispatcher, String name, Command command) {
        if (dispatcher.getRoot().getChild(name) != null) {
            // Do not merge an alias into a vanilla command or a different mod.
            return;
        }
        LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal(name)
                .requires(source -> allowed(source, command) != null)
                .executes(ctx -> execute(ctx.getSource(), command, new String[0]));

        if (!command.getRawUsage().isBlank()) {
            node.then(Commands.argument(ARGUMENTS, StringArgumentType.greedyString())
                    .executes(ctx -> execute(ctx.getSource(), command,
                            StringArgumentType.getString(ctx, ARGUMENTS).split(" ")))
                    .suggests((ctx, builder) -> {
                        CommandUser user = allowed(ctx.getSource(), command);
                        if (user == null || !(command instanceof TabCompletable tabs)) {
                            return Suggestions.empty();
                        }
                        String raw = builder.getRemaining();
                        int boundary = raw.lastIndexOf(' ');
                        String prefix = boundary < 0 ? "" : raw.substring(0, boundary + 1);
                        for (String suggestion : tabs.getSuggestions(user, raw.split(" ", -1))) {
                            builder.suggest(prefix + suggestion);
                        }
                        return builder.buildFuture();
                    }));
        }
        dispatcher.register(node);
    }

    private int execute(CommandSourceStack source, Command command, String[] args) {
        CommandUser user = allowed(source, command);
        if (user == null) return 0;
        command.onExecuted(user, args);
        return 1;
    }

    private CommandUser allowed(CommandSourceStack source, Command command) {
        if (source == null) return null;
        CommandUser user = sourceUsers.apply(source);
        // Permission provider (including its operator default and explicit overrides) lives in runtime.
        return user != null && user.hasPermission(command.getPermission()) ? user : null;
    }
}
