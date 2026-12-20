package com.infinitegamingservers.progression;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;
import net.luckperms.api.query.QueryOptions;

import java.util.List;

final class LuckPermsRanks {
    static final String CLAIMS = "ftbchunks.max_claimed";
    static final String FORCE_LOADS = "ftbchunks.max_force_loaded";

    static String validate(LuckPerms api, RankTable table) {
        var track = api.getTrackManager().getTrack(table.track());
        if (track == null) return "Missing LuckPerms track " + table.track();
        var mismatch = trackMismatch(table, track.getGroups());
        if (mismatch != null) return mismatch;
        for (String id : track.getGroups()) {
            if (api.getGroupManager().getGroup(id) == null) return "Missing LuckPerms group " + id;
        }
        for (String name : table.protectedTracks()) {
            var protectedTrack = api.getTrackManager().getTrack(name);
            if (protectedTrack != null && protectedTrack.getGroups().stream().anyMatch(track::containsGroup)) {
                return "Protected group appears on the progression track";
            }
        }
        var defaults = api.getGroupManager().getGroup("default");
        if (defaults == null) return "Missing LuckPerms group default";
        if (!table.defaultBaseline()) {
            String baselineId = table.ranks().get(0).id();
            var baseline = api.getGroupManager().getGroup(baselineId);
            if (!inherits(defaults, baselineId) && !inherits(baseline, "default")) {
                return "LuckPerms default and baseline rank " + baselineId + " must have a direct inheritance link";
            }
        }
        return null;
    }

    static boolean inherits(net.luckperms.api.model.group.Group group, String parent) {
        return group.getNodes(NodeType.INHERITANCE).stream()
                .anyMatch(node -> node.getGroupName().equals(parent) && editable(node));
    }

    static String trackMismatch(RankTable table, List<String> actual) {
        var expected = table.trackIds();
        for (int i = 0; i < Math.max(expected.size(), actual.size()); i++) {
            String configured = i < expected.size() ? expected.get(i) : "(end)";
            String found = i < actual.size() ? actual.get(i) : "(end)";
            if (!configured.equals(found)) {
                return "LuckPerms track " + table.track() + " differs at position " + (i + 1)
                        + ". ranks.json expects " + configured + ", LuckPerms has " + found;
            }
        }
        return null;
    }

    static Membership inspect(User user, RankTable table) {
        // Never treat the default group as an editable or conflicting promotion node.
        var ids = table.trackIds();
        var nodes = user.data().toCollection().stream().filter(NodeType.INHERITANCE::matches)
                .map(NodeType.INHERITANCE::cast)
                .filter(node -> ids.contains(node.getGroupName())).toList();
        var permanent = nodes.stream().filter(LuckPermsRanks::editable).toList();
        int offset = table.defaultBaseline() ? 1 : 0;
        int current = permanent.stream().mapToInt(node -> ids.indexOf(node.getGroupName()) + offset).max().orElse(0);
        boolean transientConflict = user.transientData().toCollection().stream().anyMatch(node ->
                node instanceof InheritanceNode inheritance && ids.contains(inheritance.getGroupName()));
        return new Membership(current, permanent, transientConflict || nodes.size() != permanent.size());
    }

    static boolean editable(Node node) {
        return node.getValue() && !node.hasExpiry() && node.getContexts().isEmpty();
    }

    static Limit standard(LuckPerms api, RankTable.Rank rank, User user) {
        var group = api.getGroupManager().getGroup(rank.id());
        if (group == null) return new Limit(-1, -1, 0xE9EEF3);
        var options = api.getContextManager().getQueryOptions(user).orElse(QueryOptions.nonContextual());
        var meta = group.getCachedData().getMetaData(options);
        var prefix = meta.getPrefix();
        var hex = java.util.regex.Pattern.compile("#([0-9A-Fa-f]{6})").matcher(prefix == null ? "" : prefix);
        boolean opac = meta.getMetaValue("xaero.pac_max_claims") != null
                || meta.getMetaValue("xaero.pac_max_forceloads") != null;
        String claims = meta.getMetaValue(opac ? "xaero.pac_max_claims" : CLAIMS);
        String forceLoads = meta.getMetaValue(opac ? "xaero.pac_max_forceloads" : FORCE_LOADS);
        return new Limit(parse(claims), parse(forceLoads),
                hex.find() ? Integer.parseInt(hex.group(1), 16) : 0xE9EEF3);
    }

    static boolean changesProtectedTitle(LuckPerms api, User user, RankTable ranks, RankTable.Rank target) {
        var options = api.getContextManager().getQueryOptions(user).orElse(QueryOptions.nonContextual());
        var protectedIds = new java.util.HashSet<String>();
        for (String name : ranks.protectedTracks()) {
            var track = api.getTrackManager().getTrack(name);
            if (track != null) protectedIds.addAll(track.getGroups());
        }
        protectedIds.addAll(RankTable.PROTECTED);
        protectedIds.remove("default");
        var protectedGroups = user.getInheritedGroups(options).stream()
                .filter(group -> protectedIds.contains(group.getName())).toList();
        if (protectedGroups.isEmpty()) return false;
        var next = api.getGroupManager().getGroup(target.id());
        var nextPrefixes = next.getCachedData().getMetaData(options).getPrefixes();
        var nextSuffixes = next.getCachedData().getMetaData(options).getSuffixes();
        return protectedGroups.stream().anyMatch(group -> {
            var meta = group.getCachedData().getMetaData(options);
            return !nextPrefixes.isEmpty() && !meta.getPrefixes().isEmpty() && java.util.Collections.max(nextPrefixes.keySet()) >= java.util.Collections.max(meta.getPrefixes().keySet())
                    || !nextSuffixes.isEmpty() && !meta.getSuffixes().isEmpty() && java.util.Collections.max(nextSuffixes.keySet()) >= java.util.Collections.max(meta.getSuffixes().keySet());
        });
    }

    static int parse(String value) {
        if (value == null) return -1;
        try {
            return Math.max(-1, Integer.parseInt(value));
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }

    record Membership(int current, List<InheritanceNode> editable, boolean conflicting) {}
    record Limit(int claims, int forceLoads, int color) {}
}
