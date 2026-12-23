package dev.igs.crates.preview;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class PricePreviewTest {
    private static final String SETTINGS = """
        Rewards:
          Rarities:
            common: {Name: Common, Weight: 1}
        """;
    private static final Map<String, String> KEYS = Map.of(
        "normal", "Name: Normal Key\nVirtual: true\n",
        "bonus", "Name: Bonus Key\nVirtual: true\n");
    private static final String CRATE = """
        Name: Garden
        Preview: {Enabled: true, Id: default}
        OpeningCooldown: {Enabled: true, Value: 45}
        OpeningLimits: {Amount: 9}
        Rewards:
          List:
            prize:
              Type: ITEM
              Rarity: common
              Weight: 1
              ItemsData:
                '0': {Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:"minecraft:diamond",count:4}'}}
        """;
    private static final String SINGLE = """
          normal:
            Enabled: true
            Name: Single key
            Entries:
              '0': {Type: key, Key: normal, Amount: 1}
        """;
    private static final String COMPOUND = """
          combined:
            Enabled: true
            Name: Combined keys
            Icon: {Provider: vanilla, Data: {DataVersion: 4556, Value: '{id:"minecraft:emerald",count:1}'}}
            Entries:
              0: {Type: key, Key: bonus, Amount: 2}
              '1': {Type: key, Key: normal, Amount: 3}
        """;
    private static final String DISABLED = COMPOUND.replace("Enabled: true", "Enabled: false");

    private PricePreviewTest() {}

    public static void main(String[] args) {
        var free = read("", new ArrayList<>());
        check("Missing price options leaves the original free preview", free.prices().isEmpty() && free.gate().isEmpty());

        var physical = UpstreamCatalogue.parse(SETTINGS,Map.of("normal","Name: Physical\nVirtual: false\nItemData: {Provider: vanilla, Data: {DataVersion: 4556, Value: '{count:1,id:\"minecraft:tripwire_hook\"}'}}\n"),
                Map.of("garden",source(SINGLE)),new ArrayList<UpstreamCatalogue.Picture>()::add)
            .crate("garden").orElseThrow();
        check("Imported physical key cannot become virtual payment",
            physical.prices().getFirst().entries().getFirst().key().physical() && ConfiguredOffer.from(physical).isEmpty());
        var single = read(SINGLE, new ArrayList<>());
        check("Single virtual key still projects the same reward", ConfiguredOffer.from(single).orElseThrow()
            .describe("prize").orElseThrow().quantity() == 4 && single.gate().orElseThrow().key().id().equals("normal"));
        check("Strict review still selects the original key", UpstreamCatalogue.reviewKeyId(source(SINGLE)).equals("normal"));

        var verified = new ArrayList<UpstreamCatalogue.Picture>();
        var alternative = read(COMPOUND + SINGLE, verified);
        check("Alternatives preserve configured order and keep compound entries together", alternative.prices().stream()
            .map(UpstreamCatalogue.Price::name).toList().equals(List.of("Combined keys", "Single key"))
            && alternative.prices().getFirst().entries().stream().map(UpstreamCatalogue.Gate::amount).toList().equals(List.of(2, 3))
            && alternative.prices().getFirst().entries().getFirst().key().id().equals("bonus")
            && alternative.prices().getLast().entries().getFirst().key().id().equals("normal"));
        check("Configured icon uses the existing checked item path", verified.contains(alternative.prices().getFirst().icon().orElseThrow())
            && alternative.prices().getLast().icon().isEmpty());
        check("Compound and alternative prices stay outside the held-quote subset", ConfiguredOffer.from(alternative).isEmpty()
            && ConfiguredOffer.from(read(COMPOUND, new ArrayList<>())).isEmpty());

        var mixed = read(DISABLED + SINGLE, new ArrayList<>());
        check("Disabled option is hidden without authorizing a held quote", mixed.prices().size() == 1
            && mixed.prices().getFirst().name().equals("Single key") && ConfiguredOffer.from(mixed).isEmpty());
        rejects(DISABLED, "NO_ENABLED_PRICE");
        rejects(DISABLED.replace("Key: bonus", "Key: absent") + SINGLE, "UNRESOLVED_KEY");
        rejects(COMPOUND.replace("Key: bonus", "Key: normal"), "DUPLICATE_PRICE_KEY");
        rejects(SINGLE.replace("Type: key", "Type: currency"), "CURRENCY_OR_ITEM_COST");
        rejects(SINGLE.replace("Amount: 1", "Amount: 0"), "KEY_AMOUNT");
        rejects(SINGLE.replace("Entries:\n      '0': {Type: key, Key: normal, Amount: 1}", "Entries: {}"), "COST_ENTRIES_BOUNDS");
        rejects(java.util.stream.IntStream.range(0, 10).mapToObj(i -> SINGLE.replace("  normal:", "  option" + i + ":"))
            .reduce("", String::concat), "COST_OPTIONS_BOUNDS");
        check("Larger single-key quantity remains viewable without a one-key offer", ConfiguredOffer.from(
            read(SINGLE.replace("Amount: 1", "Amount: 2"), new ArrayList<>())).isEmpty());
    }

    private static UpstreamCatalogue.Crate read(String options, List<UpstreamCatalogue.Picture> verified) {
        return UpstreamCatalogue.parse(SETTINGS, KEYS, Map.of("garden", source(options)), verified::add)
            .crate("garden").orElseThrow();
    }

    private static String source(String options) {
        return options.isEmpty() ? CRATE : CRATE + "CostOptions:\n" + options;
    }

    private static void rejects(String options, String reason) {
        try {
            read(options, new ArrayList<>());
        } catch (IllegalArgumentException e) {
            check("Refuses " + reason, e.getMessage().equals("Unsupported ExcellentCrates input: " + reason));
            return;
        }
        throw new AssertionError("Accepted " + reason);
    }

    private static void check(String label, boolean condition) {
        if (!condition) throw new AssertionError(label);
        System.out.println("PASS " + label);
    }
}
