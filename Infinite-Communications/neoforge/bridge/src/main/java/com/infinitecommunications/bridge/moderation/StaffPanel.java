package com.infinitecommunications.bridge.moderation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.infinitecommunications.bridge.Bridge;
import com.infinitecommunications.bridge.config.BridgeConfig;
import com.infinitecommunications.bridge.data.Models.Report;
import com.infinitecommunications.bridge.data.Models.PlayerRef;
import com.infinitecommunications.bridge.sanction.SanctionService;
import com.infinitecommunications.bridge.util.Durations;
import com.infinitecommunications.bridge.data.Models.SanctionType;
import com.infinitecommunications.bridge.data.Repository;
import com.infinitecommunications.bridge.permission.Permissions;
import com.infinitecommunications.bridge.report.ReportService;
import com.infinitecommunications.bridge.tabs.ChatTabs;
import com.infinitecommunications.bridge.tabs.TabsProtocol;
import com.infinitecommunications.bridge.compat.LuckPermsHook;
import com.infinitecommunications.bridge.util.Text;
import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;

/**
 * Panel staff d'InfiniteCommunicationsChat : mode lent et verrou du chat, annonces automatiques et mots filtres. Le client ne
 * fait qu'afficher et demander : chaque action est verifiee ici (permission et valeurs) avant d'aller en base.
 */
public final class StaffPanel {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Pattern SERVER_ID = Pattern.compile("[A-Za-z0-9_.-]{1,64}");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}_'.-]{1,63}\\*?");
    private static final long MIN_INTERVAL_MS = 250;
    private static final int MAX_REPORTS = 50;
    private static final Map<UUID, Long> LAST_ACTION = new ConcurrentHashMap<>();

    private StaffPanel() {
    }

    /** Sections du panel permises au joueur (0 : aucune). */
    public static int access(ServerPlayer player) {
        int access = 0;
        if (Permissions.has(player, Permissions.CHAT_MODERATE)) {
            access |= TabsProtocol.PANEL_RULES;
        }
        if (Permissions.has(player, Permissions.ANNOUNCEMENTS)) {
            access |= TabsProtocol.PANEL_ANNOUNCEMENTS;
        }
        if (Permissions.has(player, Permissions.CHAT_FILTER)) {
            access |= TabsProtocol.PANEL_FILTERS;
        }
        if (Permissions.has(player, Permissions.CHAT_MODERATE)) {
            access |= TabsProtocol.PANEL_PINS;
        }
        if (Permissions.has(player, Permissions.REPORTS) && ReportService.isEnabled()) {
            access |= TabsProtocol.PANEL_REPORTS;
        }
        if (Permissions.has(player, Permissions.HISTORY)) access |= TabsProtocol.PANEL_HISTORY;
        if (Permissions.has(player, Permissions.MUTE)) access |= TabsProtocol.PANEL_UNMUTE;
        if (Permissions.has(player, Permissions.BAN)) access |= TabsProtocol.PANEL_BAN;
        if (Permissions.has(player, Permissions.WARN)) access |= TabsProtocol.PANEL_WARN;
        if ((access & (TabsProtocol.PANEL_HISTORY | TabsProtocol.PANEL_UNMUTE | TabsProtocol.PANEL_BAN | TabsProtocol.PANEL_WARN)) != 0)
            access |= TabsProtocol.PANEL_DESK;
        return access;
    }

    public static void onRequest(TabsProtocol.PanelRequest payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && Bridge.get() != null) {
            send(player);
        }
    }

    public static void onLeave(ServerPlayer player) {
        LAST_ACTION.remove(player.getUUID());
    }

    /** Contenu du panel, limite aux sections permises au joueur (les signalements sont lus en base d'abord). */
    public static void send(ServerPlayer player) {
        Bridge bridge = Bridge.get();
        if (bridge == null || player.hasDisconnected()) {
            return;
        }
        int access = access(player);
        Repository repo = bridge.repository();
        if ((access & TabsProtocol.PANEL_REPORTS) != 0 && repo != null) {
            repo.openReports(MAX_REPORTS).thenAccept(list -> bridge.runOnMain(() -> send(player, access, list
                    .stream().map(r -> new TabsProtocol.ReportEntry(r.id(), r.targetName(), r.reporterName(), r.reason(),
                            r.serverId(), r.createdAt(), r.count())).toList())))
                    .exceptionally(error -> {
                        LOGGER.warn("[Infinite Communications Bridge] Cannot load reports : {}", error.toString());
                        bridge.runOnMain(() -> send(player, access, List.of()));
                        return null;
                    });
            return;
        }
        send(player, access, List.of());
    }

    private static void send(ServerPlayer player, int access, List<TabsProtocol.ReportEntry> reports) {
        Bridge bridge = Bridge.get();
        if (bridge == null || player.hasDisconnected()) {
            return;
        }
        ChatModeration moderation = bridge.moderation();
        List<TabsProtocol.ServerInfo> servers = new ArrayList<>(ChatTabs.servers());
        if (servers.stream().noneMatch(server -> server.id().equals(Bridge.serverId()))) {
            String name = BridgeConfig.SERVER_NAME.get();
            servers.add(0, new TabsProtocol.ServerInfo(Bridge.serverId(), name.isBlank() ? Bridge.serverId() : name, ""));
        }
        List<TabsProtocol.RuleEntry> rules = (access & TabsProtocol.PANEL_RULES) == 0 ? List.of()
                : moderation.rules().values().stream()
                .map(rule -> new TabsProtocol.RuleEntry(rule.scope(), rule.slowSeconds(), rule.locked())).toList();
        List<TabsProtocol.AnnouncementEntry> announcements = (access & TabsProtocol.PANEL_ANNOUNCEMENTS) == 0 ? List.of()
                : moderation.announcements().stream().map(a -> new TabsProtocol.AnnouncementEntry(a.id(), a.message(),
                        a.intervalMinutes(), a.servers(), a.discord(), a.enabled())).toList();
        List<TabsProtocol.FilterEntry> filters = (access & TabsProtocol.PANEL_FILTERS) == 0 ? List.of()
                : moderation.filters().stream().map(f -> new TabsProtocol.FilterEntry(f.word(), f.block())).toList();
        List<TabsProtocol.PinEntry> pins = (access & TabsProtocol.PANEL_PINS) == 0 ? List.of()
                : moderation.pins().entrySet().stream()
                .map(entry -> new TabsProtocol.PinEntry(entry.getKey(), entry.getValue())).toList();
        PacketDistributor.sendToPlayer(player, new TabsProtocol.PanelData(access, servers, rules, announcements, filters,
                pins, reports));
    }

    private static void punishmentPage(Bridge bridge, ServerPlayer player, List<String> args) {
        if (args.size() != 5) return;
        int request = Integer.parseInt(args.get(0));
        boolean mutes = "mutes".equals(args.get(1));
        int offset = Integer.parseInt(args.get(2));
        int limit = Integer.parseInt(args.get(3));
        long id = Long.parseLong(args.get(4));
        if (offset < 0 || limit < 1 || limit > 12 || id < 0) return;
        int required = mutes ? TabsProtocol.PANEL_UNMUTE : TabsProtocol.PANEL_HISTORY;
        int access = access(player);
        if ((access & required) == 0 || (id != 0 && (access & TabsProtocol.PANEL_UNMUTE) == 0)) {
            PacketDistributor.sendToPlayer(player, new TabsProtocol.Punishments(request, false, "Permission denied", List.of()));
            return;
        }
        Repository repo = bridge.repository();
        if (repo == null) {
            PacketDistributor.sendToPlayer(player, new TabsProtocol.Punishments(request, false, "Database unavailable", List.of()));
            return;
        }
        String actor = player.getGameProfile().getName();
        CompletableFuture<String> action = id == 0 ? CompletableFuture.completedFuture("")
                : repo.muteById(id).thenCompose(found -> {
                    if (found.isEmpty()) return CompletableFuture.completedFuture("Mute not found");
                    var mute = found.get();
                    return bridge.sanctions().revoke(SanctionType.MUTE, new PlayerRef(mute.uuid(), mute.name()), actor, true, id)
                            .thenApply(changed -> changed.isEmpty() ? "Mute is no longer current" : "Unmuted " + mute.name());
                });
        action.thenCompose(notice -> repo.punishmentPage(mutes, offset, limit + 1).thenApply(rows ->
                new TabsProtocol.Punishments(request, rows.size() > limit, notice, rows.stream().limit(limit)
                        .map(r -> new TabsProtocol.Punishment(r.id(), r.name(), r.kind(), r.actor(), r.reason(),
                                r.server(), r.created(), r.expires(), r.state(), r.endedBy(), r.ended())).toList())))
                .exceptionally(error -> {
                    LOGGER.warn("Cannot process punishment panel request", error);
                    return new TabsProtocol.Punishments(request, false, "Could not verify status. Refresh.", List.of());
                }).thenAccept(result -> bridge.runOnMain(() -> {
                    if (Bridge.get() == bridge && !player.hasDisconnected() && (access(player) & required) != 0) {
                        PacketDistributor.sendToPlayer(player, result);
                    }
                }));
    }


    private static TabsProtocol.StaffDetails notice(int request, String text) {
        return new TabsProtocol.StaffDetails(request, "", "", 0, 0, List.of(text));
    }

    private static CompletableFuture<TabsProtocol.StaffDetails> profile(Repository repo, int request, String name,
                                                                        int rights, String status) {
        boolean history = (rights & TabsProtocol.PANEL_HISTORY) != 0;
        boolean reports = (rights & TabsProtocol.PANEL_REPORTS) != 0;
        return repo.profile(name, reports).thenCompose(found -> {
            if (found.isEmpty()) return CompletableFuture.completedFuture(notice(request, "Player not found."));
            var p = found.get();
            var target = p.player();
            long now = System.currentTimeMillis();
            var mute = repo.findActive(target.uuid(), SanctionType.MUTE, now);
            var ban = repo.findActive(target.uuid(), SanctionType.BAN, now);
            var past = repo.history(target.uuid(), 12);
            var servers = repo.loadServers();
            return CompletableFuture.allOf(mute, ban, past, servers).thenApply(done -> {
                List<String> lines = new ArrayList<>();
                if (!status.isBlank()) lines.add(status);
                if (history) {
                    String current = servers.join().stream().filter(s -> s.isOnline(now)
                            && s.names().stream().anyMatch(target.name()::equalsIgnoreCase))
                            .map(s -> s.serverId()).findFirst().orElse("Offline");
                    lines.add("Presence: " + current + "   •   Last server: " + p.server());
                    lines.add("Last seen: " + java.time.Instant.ofEpochMilli(p.seen()));
                    lines.add("Previous names: " + (p.aliases().isEmpty() ? "None recorded" : String.join(", ", p.aliases())));
                }
                long muteId = (rights & TabsProtocol.PANEL_UNMUTE) != 0 ? mute.join().map(s -> s.id()).orElse(0L) : 0;
                long banId = (rights & TabsProtocol.PANEL_BAN) != 0 ? ban.join().map(s -> s.id()).orElse(0L) : 0;
                if (muteId > 0) lines.add("Active mute #" + muteId);
                if (banId > 0) lines.add("Active ban #" + banId);
                if (history) {
                    lines.add("Recent punishments (" + past.join().size() + ")");
                    for (var s : past.join()) {
                        String state = s.type() == SanctionType.WARN ? "Issued" : s.isInEffect(now) ? "Active" : "Ended";
                        lines.add("#" + s.id() + " " + s.type() + " • " + state + " • " + s.actor() + " • "
                                + java.time.Instant.ofEpochMilli(s.createdAt()) + " • " + s.reason());
                    }
                }
                if (reports) lines.addAll(p.cases());
                return new TabsProtocol.StaffDetails(request, target.name(), target.uuid().toString(), muteId, banId, lines);
            });
        });
    }

    private static CompletableFuture<TabsProtocol.StaffDetails> deskAction(Bridge bridge, ServerPlayer staff,
            int request, int rights, List<String> args) {
        Repository repo = bridge.repository();
        if (repo == null) return CompletableFuture.completedFuture(notice(request, "Database unavailable."));
        String action = args.get(1);
        String name = args.get(2);
        if ("evidence".equals(action)) {
            if ((rights & TabsProtocol.PANEL_REPORTS) == 0) throw new IllegalArgumentException();
            return repo.evidence(Long.parseLong(name)).thenApply(lines ->
                    new TabsProtocol.StaffDetails(request, "", "", 0, 0, lines));
        }
        if ((rights & TabsProtocol.PANEL_DESK) == 0 || !name.matches("[A-Za-z0-9_]{1,16}")) throw new IllegalArgumentException();
        if ("lookup".equals(action)) return profile(repo, request, name, rights, "");
        SanctionType type = switch (action) {
            case "Mute", "Unmute" -> SanctionType.MUTE;
            case "Ban", "Unban" -> SanctionType.BAN;
            case "Warn" -> SanctionType.WARN;
            default -> throw new IllegalArgumentException();
        };
        int required = switch (type) {
            case MUTE -> TabsProtocol.PANEL_UNMUTE;
            case BAN -> TabsProtocol.PANEL_BAN;
            case WARN -> TabsProtocol.PANEL_WARN;
        };
        UUID targetId = UUID.fromString(args.get(3));
        if ((rights & required) == 0 || staff.getUUID().equals(targetId)) throw new IllegalArgumentException();
        String actor = staff.getGameProfile().getName();
        boolean revoke = action.startsWith("Un");
        long expected = Long.parseLong(args.get(6));
        String reason = args.get(5).strip();
        if (revoke && expected <= 0) throw new IllegalArgumentException();
        if (!revoke && (reason.isBlank() || reason.length() > 256 || reason.chars().anyMatch(Character::isISOControl))) {
            return CompletableFuture.completedFuture(notice(request, "Enter a reason (1–256 characters)."));
        }
        Long duration = !revoke && type != SanctionType.WARN && !"perm".equals(args.get(4))
                ? Durations.parse(args.get(4)) : null;
        if (duration != null && (duration <= 0 || duration > 315360000000L)) throw new IllegalArgumentException();
        return repo.findPlayerByName(name).thenCompose(found -> {
            PlayerRef target = found.filter(t -> t.uuid().equals(targetId)).orElseThrow();
            if (revoke) return bridge.sanctions().revoke(type, target, actor, true, expected)
                    .thenApply(rows -> rows.isEmpty() ? "No change. Entry expired or replaced." : action + " completed.");
            return bridge.sanctions().apply(new SanctionService.Request(type, target, duration, reason, actor,
                    SanctionService.ORIGIN_MINECRAFT, true)).thenApply(saved -> action + " recorded as #" + saved.id());
        }).thenCompose(status -> profile(repo, request, name, rights, status));
    }

    private static void desk(Bridge bridge, ServerPlayer player, List<String> args, boolean throttled) {
        if (args.size() < 3) return;
        int request;
        try { request = Integer.parseInt(args.get(0)); } catch (NumberFormatException e) { return; }
        int rights = access(player);
        if (throttled) {
            PacketDistributor.sendToPlayer(player, notice(request, "Please wait a moment and retry."));
            return;
        }
        CompletableFuture<TabsProtocol.StaffDetails> result;
        try {
            result = deskAction(bridge, player, request, rights, args);
        } catch (RuntimeException invalid) {
            PacketDistributor.sendToPlayer(player, notice(request, "Check the player, duration and permissions. Self-actions are disabled."));
            return;
        }
        result.whenComplete((reply, error) -> bridge.runOnMain(() -> {
            if (player.hasDisconnected() || Bridge.get() != bridge) return;
            if (error != null) LOGGER.warn("Staff request failed", error);
            PacketDistributor.sendToPlayer(player, error == null && (access(player) & rights) == rights ? reply :
                    notice(request, "Could not confirm status. Look up the player again."));
        }));
    }


    public static void onAction(TabsProtocol.PanelAction payload, IPayloadContext context) {
        Bridge bridge = Bridge.get();
        if (bridge == null || !(context.player() instanceof ServerPlayer player)) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean announcement = "announce_add".equals(payload.kind()) || "announce_edit".equals(payload.kind());
        for (int i = 0; i < payload.args().size(); i++) {
            if (payload.args().get(i).length() > (announcement && i == 0 ? 4096 : 512)) return;
        }
        Long last = LAST_ACTION.put(player.getUUID(), now);
        if ("desk".equals(payload.kind())) {
            desk(bridge, player, payload.args(), last != null && now - last < MIN_INTERVAL_MS);
            return;
        }
        if ("punishments".equals(payload.kind())) {
            try {
                if (last != null && now - last < MIN_INTERVAL_MS && !payload.args().isEmpty()) {
                    PacketDistributor.sendToPlayer(player, new TabsProtocol.Punishments(Integer.parseInt(payload.args().get(0)),
                            false, "Too fast. Refresh to retry.", List.of()));
                } else {
                    punishmentPage(bridge, player, payload.args());
                }
            } catch (NumberFormatException ignored) { }
            return;
        }
        if (last != null && now - last < MIN_INTERVAL_MS) {
            return;
        }
        CompletableFuture<Void> done;
        try {
            done = perform(bridge, player, payload.kind(), payload.args());
        } catch (RuntimeException e) {
            // Valeurs invalides (client modifie) : on renvoie simplement l'etat actuel.
            done = null;
        }
        if (done == null) {
            send(player);
            return;
        }
        done.whenComplete((v, error) -> {
            if (error != null) {
                LOGGER.warn("[Infinite Communications Bridge] Staff panel action failed : {}", error.toString());
            }
            bridge.runOnMain(() -> send(player));
        });
    }

    /** @return l'action en cours, ou null si elle est refusee (permission, valeurs) */
    private static CompletableFuture<Void> perform(Bridge bridge, ServerPlayer player, String kind, List<String> args) {
        Repository repo = bridge.repository();
        if (repo == null) {
            return null;
        }
        ChatModeration moderation = bridge.moderation();
        String by = player.getGameProfile().getName();
        int access = access(player);
        switch (kind) {
            case "rule" -> {
                if ((access & TabsProtocol.PANEL_RULES) == 0) {
                    return null;
                }
                String scope = ChatModeration.ALL.equals(args.get(0)) ? ChatModeration.ALL : moderation.resolveScope(args.get(0));
                if (scope == null) {
                    return null;
                }
                return moderation.setRule(scope, Integer.parseInt(args.get(1)), Boolean.parseBoolean(args.get(2)), by);
            }
            case "announce_now" -> {
                if ((access & TabsProtocol.PANEL_ANNOUNCEMENTS) == 0) return null;
                long id = Long.parseLong(args.get(0));
                var item = moderation.announcements().stream().filter(a -> a.id() == id).findFirst().orElseThrow();
                LOGGER.info("{} broadcast announcement #{} to {}", by, id, item.servers());
                return repo.publishChat(Bridge.serverId(), "", item.discord() ? "discord" : "", item.message(),
                        item.servers(), "manual_announcement").thenRun(() -> bridge.runOnMain(() ->
                        moderation.deliverManual(item.message(), item.servers(), item.discord())));
            }
            case "announce_add", "announce_edit" -> {
                if ((access & TabsProtocol.PANEL_ANNOUNCEMENTS) == 0) {
                    return null;
                }
                String message = args.get(0).replace("\r\n", "\n").trim();
                int minutes = Integer.parseInt(args.get(1));
                String servers = servers(args.get(2));
                if (message.isEmpty() || message.length() > 4096 || message.chars().anyMatch(ch -> ch != 10 && Character.isISOControl(ch)) || LuckPermsHook.formatAnnouncement(message).getString().isBlank()
                        || minutes < 1 || minutes > 1440 || servers == null) {
                    return null;
                }
                if ("announce_edit".equals(kind)) {
                    long id = Long.parseLong(args.get(4));
                    return repo.editAnnouncement(id, message, minutes, servers, Boolean.parseBoolean(args.get(3)))
                            .thenCompose(v -> moderation.changed());
                }
                LOGGER.info("[Moderation] {} added announcement ({} min, {}) : {}", by, minutes, servers, message);
                return repo.addAnnouncement(message, minutes, servers, Boolean.parseBoolean(args.get(3)), by)
                        .thenCompose(v -> moderation.changed());
            }
            case "announce_toggle" -> {
                if ((access & TabsProtocol.PANEL_ANNOUNCEMENTS) == 0) {
                    return null;
                }
                return repo.setAnnouncementEnabled(Long.parseLong(args.get(0)), Boolean.parseBoolean(args.get(1)))
                        .thenCompose(v -> moderation.changed());
            }
            case "announce_delete" -> {
                if ((access & TabsProtocol.PANEL_ANNOUNCEMENTS) == 0) {
                    return null;
                }
                LOGGER.info("[Moderation] {} removed announcement {}", by, args.get(0));
                return repo.deleteAnnouncement(Long.parseLong(args.get(0))).thenCompose(v -> moderation.changed());
            }
            case "filter_set" -> {
                String word = args.get(0).trim().toLowerCase(Locale.ROOT);
                if ((access & TabsProtocol.PANEL_FILTERS) == 0 || !WORD.matcher(word).matches()) {
                    return null;
                }
                LOGGER.info("[Moderation] {} filtered \"{}\" ({})", by, word, Boolean.parseBoolean(args.get(1)) ? "bloque" : "masque");
                return repo.setChatFilter(word, Boolean.parseBoolean(args.get(1)), by).thenCompose(v -> moderation.changed());
            }
            case "filter_delete" -> {
                if ((access & TabsProtocol.PANEL_FILTERS) == 0) {
                    return null;
                }
                LOGGER.info("[Moderation] {} removed filter \"{}\"", by, args.get(0));
                return repo.deleteChatFilter(args.get(0)).thenCompose(v -> moderation.changed());
            }
            case "pin_set" -> {
                if ((access & TabsProtocol.PANEL_PINS) == 0) {
                    return null;
                }
                String scope = ChatModeration.ALL.equals(args.get(0)) ? ChatModeration.ALL : moderation.resolveScope(args.get(0));
                String message = args.get(1).replace('\n', ' ').trim();
                if (scope == null || Text.stripFormatting(message).isBlank() || message.length() > 256) {
                    return null;
                }
                LOGGER.info("[Moderation] {} pinned ({}) : {}", by, scope, message);
                return repo.setChatPin(scope, message, by).thenCompose(v -> moderation.changed());
            }
            case "pin_delete" -> {
                if ((access & TabsProtocol.PANEL_PINS) == 0) {
                    return null;
                }
                LOGGER.info("[Moderation] {} unpinned message ({})", by, args.get(0));
                return repo.deleteChatPin(args.get(0)).thenCompose(v -> moderation.changed());
            }
            case "report" -> {
                String action = args.get(1);
                boolean allowed = (access & TabsProtocol.PANEL_REPORTS) != 0 && switch (action) {
                    case ReportService.ACTION_IGNORE -> true;
                    case ReportService.ACTION_MUTE -> Permissions.has(player, Permissions.MUTE);
                    case ReportService.ACTION_BAN -> Permissions.has(player, Permissions.BAN);
                    default -> false;
                };
                if (!allowed) {
                    return null;
                }
                long id = Long.parseLong(args.get(0));
                return repo.findReport(id).thenCompose(found -> bridge.reports().handleAction(id, action, by)
                        .thenAccept(outcome -> {
                            bridge.runOnMain(() -> player.sendSystemMessage(Component.literal(outcome.message())));
                            // Traite ici : les boutons du message Discord n'ont plus lieu d'etre.
                            if (outcome.handled() && bridge.discord().isReady()) {
                                found.map(Report::messageId).ifPresent(bridge.discord()::clearReportButtons);
                            }
                        }));
            }
            default -> {
                return null;
            }
        }
    }

    /** "*" ou une liste d'identifiants de serveurs valides ; null sinon. */
    private static String servers(String value) {
        if (ChatModeration.ALL.equals(value)) {
            return value;
        }
        List<String> ids = new ArrayList<>();
        for (String id : value.split(",")) {
            String clean = id.trim();
            if (!SERVER_ID.matcher(clean).matches()) {
                return null;
            }
            ids.add(clean);
        }
        String joined = String.join(",", ids);
        return ids.isEmpty() || joined.length() > 255 ? null : joined;
    }
}
