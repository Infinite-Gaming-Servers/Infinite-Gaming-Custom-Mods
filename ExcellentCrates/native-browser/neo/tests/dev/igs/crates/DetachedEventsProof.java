package dev.igs.crates;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.*;
import net.minecraft.commands.*;
import net.minecraft.core.RegistryAccess;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import dev.igs.crates.preview.NeoPreview;

/** Actual NeoForge event bus and Brigadier, detached. Deliberately no ServerPlayer or fake login. */
public final class DetachedEventsProof {
    private static void ck(String detail,boolean yes){if(!yes)throw new AssertionError(detail);System.out.println("PASS E "+detail);}
    public static void run(RegistryAccess registries,CommandSourceStack unowned)throws Exception{
        var context=Commands.createValidationContext(registries);
        var bus=BusBuilder.builder().build();
        CratesServerModule.bindReadOnly(bus,new NeoPreview());
        var integrated=new CommandDispatcher<CommandSourceStack>();
        bus.post(new RegisterCommandsEvent(integrated,Commands.CommandSelection.INTEGRATED,context));
        ck("actual NeoForge event refuses integrated command selection",integrated.getRoot().getChild("igscrates")==null);
        var all=new CommandDispatcher<CommandSourceStack>();
        bus.post(new RegisterCommandsEvent(all,Commands.CommandSelection.ALL,context));
        ck("actual NeoForge all-environments command selection is not treated as verified dedicated owner",all.getRoot().getChild("igscrates")==null);
        var nativeD=new CommandDispatcher<CommandSourceStack>();
        bus.post(new RegisterCommandsEvent(nativeD,Commands.CommandSelection.DEDICATED,context));
        var root=nativeD.getRoot().getChild("igscrates");
        boolean enabled = "enabled".equals(System.getenv("IGS_CRATES_PLAY"));
        var play = root == null ? null : root.getChild("play");
        ck("player commands require explicit opt-in and reject detached operators",
            enabled ? play != null && !play.canUse(unowned) && noExecution(nativeD,"igscrates play inbox",unowned)
                && play.getChildren().stream().map(x->x.getName()).collect(java.util.stream.Collectors.toSet())
                    .equals(Set.of("inbox","open","physical","withdraw","claim")) : play == null);
        var browse=root==null?null:root.getChild("browse");
        ck("actual dedicated command registration binds a single command root with seven browse children",
            root!=null&&browse!=null&&root.getChildren().size()==(enabled?2:1)&&
            browse.getChildren().stream().map(x->x.getName()).collect(java.util.stream.Collectors.toSet()).equals(Set.of("list","preview","milestones","status","reload","validate","keys")));
        ck("actual installed callback predicate fails closed without a stock player, even when the detached console has level 4",
            !root.canUse(unowned)&&!browse.canUse(unowned)&&noExecution(nativeD,"igscrates browse list",unowned)
            &&nativeD.getCompletionSuggestions(nativeD.parse("igscr",unowned)).join().getList().stream().noneMatch(x->"igscrates".equals(x.getText())));
        bus.post(new RegisterCommandsEvent(nativeD,Commands.CommandSelection.DEDICATED,context));
        ck("duplicate actual NeoForge event cannot add new owners, children, command aliases or grant hooks",
            nativeD.getRoot().getChild("igscrates")==root&&root.getChild("browse")==browse&&root.getChildren().size()==(enabled?2:1)
            &&nativeD.getRoot().getChild("crates")==null&&browse.getChild("open")==null);
        var foreignBus=BusBuilder.builder().build();
        CratesServerModule.bindReadOnly(foreignBus,new NeoPreview());
        foreignBus.addListener(EventPriority.NORMAL,RegisterCommandsEvent.class,e->e.getDispatcher()
             .register(LiteralArgumentBuilder.<CommandSourceStack>literal("igscrates").executes(x->41)
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("other_owner").executes(x->42))));
        var other=new CommandDispatcher<CommandSourceStack>();
        foreignBus.post(new RegisterCommandsEvent(other,Commands.CommandSelection.DEDICATED,context));
        var foreign=other.getRoot().getChild("igscrates");
        ck("earlier actual NeoForge event owner remains exactly in control despite module listener registered first",
            foreign!=null&&foreign.getChildren().size()==1&&foreign.getChild("browse")==null
            &&other.execute("igscrates",unowned)==41&&other.execute("igscrates other_owner",unowned)==42&&other.getRoot().getChild("crates")==null);
    }
    private static boolean noExecution(CommandDispatcher<CommandSourceStack> d,String s,CommandSourceStack source){
        try{return d.execute(s,source)==0;}catch(CommandSyntaxException e){return true;}
    }
}
