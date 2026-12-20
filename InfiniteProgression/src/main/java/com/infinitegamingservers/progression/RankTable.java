package com.infinitegamingservers.progression;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record RankTable(int schemaVersion, String track, List<Rank> ranks, Set<String> protectedTracks) {
    public static final long TICKS_PER_HOUR = 72_000;
    static final Set<String> PROTECTED = Set.of("default", "noble", "chancellor", "sovereign",
            "helper", "moderator", "admin", "dev", "staff_manager", "wife", "owner");

    public RankTable {
        if (schemaVersion != 1 || !validId(track) || ranks == null || ranks.isEmpty() || ranks.size() > 128
                || protectedTracks == null || !protectedTracks.containsAll(Set.of("staff", "donor"))
                || protectedTracks.stream().anyMatch(id -> !validId(id)) || protectedTracks.contains(track)) {
            throw new IllegalArgumentException("Invalid rank table");
        }
        ranks = List.copyOf(ranks);
        protectedTracks = Set.copyOf(protectedTracks);
        var ids = new HashSet<String>();
        long previous = -1;
        for (Rank rank : ranks) {
            boolean implicitDefault = ids.isEmpty() && ranks.size() > 1 && "default".equals(rank.id());
            if (!validId(rank.id()) || (PROTECTED.contains(rank.id()) && !implicitDefault) || !ids.add(rank.id())
                    || rank.hours() <= previous || rank.hours() > Long.MAX_VALUE / TICKS_PER_HOUR
                    || rank.name() == null || rank.name().isBlank() || rank.name().length() > 48
                    || rank.texture() == null || rank.texture().length() > 128
                    || !rank.texture().matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || rank.texture().contains("..")) {
                throw new IllegalArgumentException("Invalid rank definition for " + rank.id());
            }
            previous = rank.hours();
        }
        if (ranks.get(0).hours() != 0) {
            throw new IllegalArgumentException("The baseline threshold must be zero");
        }
    }

    private static boolean validId(String id) {
        return id != null && id.matches("[a-z0-9_-]{1,64}");
    }

    public List<String> ids() {
        return ranks.stream().map(Rank::id).toList();
    }

    boolean defaultBaseline() {
        return ranks.get(0).id().equals("default");
    }

    // Some tracks only contain earned groups. The display table still starts at zero hours.
    List<String> trackIds() {
        return ids().subList(defaultBaseline() ? 1 : 0, ranks.size());
    }

    public int eligible(long ticks) {
        for (int index = ranks.size() - 1; index > 0; index--) {
            if (ticks >= ranks.get(index).ticks()) return index;
        }
        return 0;
    }

    public Progress progress(int current, long ticks) {
        if (current == ranks.size() - 1) return new Progress(1, 0);
        long start = ranks.get(current).ticks();
        long end = ranks.get(current + 1).ticks();
        long played = Math.max(start, Math.min(ticks, end)) - start;
        return new Progress((double) played / (end - start), end - Math.max(0, Math.min(ticks, end)));
    }

    public record Rank(String id, String name, long hours, String texture) {
        public long ticks() { return hours * TICKS_PER_HOUR; }
    }

    public record Progress(double fraction, long remaining) {}
}
