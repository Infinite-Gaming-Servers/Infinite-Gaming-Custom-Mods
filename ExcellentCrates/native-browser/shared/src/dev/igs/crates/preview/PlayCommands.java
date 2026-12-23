package dev.igs.crates.preview;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.CommandNode;
import java.security.SecureRandom;
import java.util.*;
import java.util.function.*;

/** Only the server thread handles players and stacks. Only the ledger worker makes reservations. */
final class PlayCommands<S> {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final Supplier<KeyCommands<S>> service;
    private final Supplier<UpstreamCatalogue> catalogue;
    private final Predicate<S> access;
    private final Function<S,String> held;
    private final Consumer<S> consume;
    interface Delivery<S> { boolean apply(S source,String outcome,String receipt); }
    private final Delivery<S> deliver;

    PlayCommands(Supplier<KeyCommands<S>> service, Supplier<UpstreamCatalogue> catalogue,
                 Predicate<S> access, Function<S,String> held, Consumer<S> consume, Delivery<S> deliver) {
        this.service = service;
        this.catalogue = catalogue;
        this.access = access;
        this.held = held;
        this.consume = consume;
        this.deliver = deliver;
    }

    void register(CommandNode<S> root) {
        var play = LiteralArgumentBuilder.<S>literal("play").requires(access);
        play.then(LiteralArgumentBuilder.<S>literal("inbox").executes(c -> run(c, "inbox",0)));
        for (String action : List.of("open","physical","withdraw","claim")) {
            var command = LiteralArgumentBuilder.<S>literal(action);
            var request = RequiredArgumentBuilder.<S,String>argument("request", StringArgumentType.word())
                .executes(c -> run(c, action,0));
            if (action.equals("open") || action.equals("physical")) {
                request.then(RequiredArgumentBuilder.<S,Integer>argument("price",
                    com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,9))
                    .executes(c -> run(c,action,c.getArgument("price",Integer.class))));
            }
            if (action.equals("claim")) command.then(request);
            else command.then(RequiredArgumentBuilder.<S,String>argument("id", StringArgumentType.word()).then(request));
            play.then(command);
        }
        root.addChild(play.build());
    }

    private int run(CommandContext<S> c, String action, int option) {
        S source = c.getSource();
        if (!access.test(source)) return 0;
        var keys = service.get();
        var owner = keys.actor.apply(source);
        Predicate<S> live = s -> service.get() == keys && access.test(s) && owner.equals(keys.actor.apply(s));
        try {
            if (action.equals("inbox")) {
                return keys.job(source, live, ledger -> ledger.inbox(owner), rows -> {
                    if (rows.isEmpty()) keys.feedback.accept(source, "No pending crate deliveries.");
                    for (var row : rows) keys.feedback.accept(source, row.request() + " " + row.state());
                });
            }
            UUID request = KeyCommands.uuid(c, "request");
            if (action.equals("claim")) {
                UUID attempt = UUID.randomUUID();
                return keys.job(source, ignored -> true, ledger -> ledger.begin(owner,request,attempt), result -> {
                    boolean sent = live.test(source) && deliver.apply(source,result.outcome(),KeyCommands.RECEIPT + attempt);
                    keys.job(source, live, ledger -> {
                        ledger.finish(owner,request,attempt,sent);
                        return sent;
                    }, ok -> keys.feedback.accept(source, ok ? "Delivered " + request
                        : "Delivery retained. Check empty inventory slots and retry " + request));
                });
            }
            String id = StringArgumentType.getString(c,"id");
            if (!id.matches("[a-z][a-z0-9_-]{0,31}")) throw new IllegalArgumentException();
            boolean withdraw = action.equals("withdraw");
            OpeningLedger.Offer offer = withdraw ? new OpeningLedger.Offer(null,id,1,0,0,null)
                : offer(catalogue.get().crate(id).orElseThrow(IllegalArgumentException::new),option,action.equals("physical"));
            String name = action.equals("physical") ? held.apply(source) : "";
            UUID token = null;
            if (action.equals("physical")) {
                String prefix = "IGS Key " + offer.key() + " ";
                if (offer.amount() != 1 || !name.startsWith(prefix)) throw new IllegalArgumentException();
                token = UUID.fromString(name.substring(prefix.length()));
                if (!name.equals(prefix + token)) throw new IllegalArgumentException();
            }
            UUID serial = token;
            return keys.job(source, live, ledger -> ledger.reserve(owner,request,offer,serial), result -> {
                if (serial != null && name.equals(held.apply(source))) consume.accept(source);
                keys.feedback.accept(source, result.state() + " " + request
                    + (result.state().equals("READY") ? " /igscrates play claim " + request : ""));
            });
        } catch (IllegalArgumentException invalid) {
            keys.feedback.accept(source,"Check the UUID, approved crate, price number and held key.");
            return 0;
        }
    }

    static OpeningLedger.Offer offer(UpstreamCatalogue.Crate crate, int option, boolean physical) {
        var prices = crate.prices();
        if (option == 0 && prices.size() == 1) option = 1;
        if (option < 1 || option > prices.size() || crate.odds().isEmpty())
            throw new IllegalArgumentException();
        var entries = prices.get(option-1).entries();
        if (entries.isEmpty()) throw new IllegalArgumentException();
        var fee = entries.get(0);
        if (fee.key().physical() && !physical) throw new IllegalArgumentException();
        Map<String,Integer> extras = new TreeMap<>();
        for (int i = 1; i < entries.size(); i++) {
            var entry = entries.get(i);
            if (extras.put(entry.key().id(),entry.amount()) != null) throw new IllegalArgumentException();
        }
        var steps = crate.milestones();
        for (var row : crate.odds()) {
            int count = row.reward().contents().size();
            if (count < 1 || count > 36 || steps.endpoints().stream()
                    .anyMatch(m -> count + m.reward().contents().size() > 36))
                throw new IllegalArgumentException();
        }
        return new OpeningLedger.Offer(crate.id(),fee.key().id(),fee.amount(),crate.openingLimit(),
            crate.cooldownSeconds(), number -> {
                double draw = RANDOM.nextDouble();
                var winner = crate.odds().get(crate.odds().size()-1).reward();
                for (var row : crate.odds()) {
                    draw -= row.chance();
                    if (draw < 0) { winner = row.reward(); break; }
                }
                var items = new ArrayList<>(winner.contents());
                if (steps.visible()) {
                    long progress = steps.repeats() ? (number - 1) % steps.finalThreshold() + 1 : number;
                    for (var step : steps.endpoints())
                        if (step.threshold() == progress) items.addAll(step.reward().contents());
                }
                var result = new StringJoiner(",");
                for (var item : items) result.add(item.item() + "/" + item.count());
                return result.toString();
            },extras);
    }
}
