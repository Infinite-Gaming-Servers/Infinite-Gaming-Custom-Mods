package com.infinitecommunications.verifier;

import com.infinitecommunications.bridge.data.Repository;
import com.infinitecommunications.bridge.db.Database;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

/** Redeems Bridge verification codes without running Minecraft. */
public final class Verifier extends ListenerAdapter {
    private final Repository repository;
    private final String guildId;
    private final String roleId;
    private final Map<Long, Integer> attempts = new HashMap<>();
    private long windowStart = System.nanoTime();

    private Verifier(Repository repository, String guildId, String roleId) {
        this.repository = repository;
        this.guildId = guildId;
        this.roleId = roleId;
    }

    public static void main(String[] args) {
        try {
            start();
        } catch (Exception error) {
            System.err.println("Verifier startup failed (" + error.getClass().getSimpleName()
                    + "). Check the Discord token, guild, role and database settings.");
            System.exit(1);
        }
    }

    private static void start() throws Exception {
        String guildId = required("IGS_VERIFIER_GUILD_ID");
        String roleId = System.getenv("IGS_VERIFIER_ROLE_ID");
        String token = required("IGS_VERIFIER_TOKEN");
        Database database = Database.connect(required("IGS_DB_HOST"),
                Integer.parseInt(setting("IGS_DB_PORT", "3306")), required("IGS_DB_NAME"),
                required("IGS_DB_USER"), required("IGS_DB_PASSWORD"),
                setting("IGS_DB_PARAMETERS", "sslMode=REQUIRED"), setting("IGS_DB_TABLE_PREFIX", "ab_"), 3);
        JDA jda = null;
        try {
            jda = JDABuilder.createLight(token)
                    .addEventListeners(new Verifier(new Repository(database), guildId, roleId))
                    .build();
            JDA connection = jda;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                connection.shutdownNow();
                database.close();
            }, "Verifier shutdown"));
            var guild = jda.awaitReady().getGuildById(guildId);
            if (guild == null || (roleId != null && guild.getRoleById(roleId) == null)) {
                throw new IllegalArgumentException("Configured guild or verification role unavailable");
            }
            guild.upsertCommand(Commands.slash("verify", "Link your Minecraft and Discord accounts.")
                    .addOption(OptionType.STRING, "code", "The code from Minecraft", true)).complete();
            System.out.println("Infinite Communications Verifier is ready.");
        } catch (Exception error) {
            if (jda != null) {
                jda.shutdownNow();
            }
            database.close();
            throw error;
        }
    }

    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        if (!event.getName().equals("verify") || event.getGuild() == null
                || !event.getGuild().getId().equals(guildId)) {
            return;
        }
        event.deferReply(true).queue(hook -> {
            var option = event.getOption("code");
            String code = option == null ? "" : option.getAsString()
                    .replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
            long discordId = event.getUser().getIdLong();
            if (!allowAttempt(discordId)) {
                hook.editOriginal("Too many attempts. Try again in a few minutes.").queue();
                return;
            }
            if (!code.matches("[A-Z0-9]{6}")) {
                hook.editOriginal("That code is invalid or expired. Request a new code in Minecraft.").queue();
                return;
            }
            repository.redeemCode(hash(code), discordId, System.currentTimeMillis())
                    .whenComplete((result, error) -> {
                        if (error != null) {
                            System.err.println("Verification database request failed (" + error.getClass().getSimpleName() + ").");
                            hook.editOriginal("Verification is temporarily unavailable. Please try again.").queue();
                            return;
                        }
                        switch (result.status()) {
                            case INVALID_CODE -> hook.editOriginal("That code is invalid or expired. Request a new code in Minecraft.").queue();
                            case ACCOUNT_ALREADY_LINKED -> hook.editOriginal("That Minecraft account is already linked.").queue();
                            case DISCORD_ALREADY_LINKED -> hook.editOriginal("This Discord account is already linked.").queue();
                            case SUCCESS -> {
                                var role = roleId == null ? null : event.getGuild().getRoleById(roleId);
                                if (role == null && roleId == null) {
                                    hook.editOriginal("Minecraft account verified for the network.").queue();
                                } else if (role == null) {
                                    hook.editOriginal("Account verified. Ask staff to restore the Discord verification role.").queue();
                                } else {
                                    event.getGuild().addRoleToMember(UserSnowflake.fromId(discordId), role).queue(
                                            ignored -> hook.editOriginal("Minecraft account verified for the network.").queue(),
                                            failure -> hook.editOriginal("Account verified. Ask staff for the Discord verification role.").queue());
                                }
                            }
                        }
                    });
        }, error -> System.err.println("Could not acknowledge a verification command."));
    }

    private synchronized boolean allowAttempt(long user) {
        long now = System.nanoTime();
        if (now - windowStart >= TimeUnit.MINUTES.toNanos(5)) {
            attempts.clear();
            windowStart = now;
        }
        int count = attempts.getOrDefault(user, 0);
        if (count >= 5 || (count == 0 && attempts.size() >= 10_000)) {
            return false;
        }
        attempts.put(user, count + 1);
        return true;
    }

    private static String hash(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing " + name);
        }
        return value;
    }

    private static String setting(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : value;
    }
}
