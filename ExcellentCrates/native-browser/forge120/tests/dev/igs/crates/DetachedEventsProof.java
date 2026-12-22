package dev.igs.crates;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.*;
import net.minecraft.commands.*;
import net.minecraft.core.RegistryAccess;
import net.minecraftforge.event.RegisterCommandsEvent;
import dev.igs.crates.preview.ForgePreview;

/** Concrete Forge command event and Brigadier, direct lifecycle handler only.
 *  The stock event bus adds native metadata during real ModLauncher transformation; no bypass in this detached process.
 */
public final class DetachedEventsProof {
    private static void ck(String detail,boolean yes){if(!yes)throw new AssertionError(detail);System.out.println("PASS E "+detail);}
    public static void run(RegistryAccess registries,CommandSourceStack unowned)throws Exception{
        var context=Commands.createValidationContext(registries);
        var browser=new ForgePreview();
        var integrated=new CommandDispatcher<CommandSourceStack>();
        CratesServerModule.registerReadOnly(browser,new RegisterCommandsEvent(integrated,Commands.CommandSelection.INTEGRATED,context));
        ck("actual Forge event refuses integrated command selection",integrated.getRoot().getChild("igscrates")==null);
        var all=new CommandDispatcher<CommandSourceStack>();
        CratesServerModule.registerReadOnly(browser,new RegisterCommandsEvent(all,Commands.CommandSelection.ALL,context));
        ck("actual Forge all-environments command selection is not treated as verified dedicated owner",all.getRoot().getChild("igscrates")==null);
        var nativeD=new CommandDispatcher<CommandSourceStack>();
        CratesServerModule.registerReadOnly(browser,new RegisterCommandsEvent(nativeD,Commands.CommandSelection.DEDICATED,context));
        var root=nativeD.getRoot().getChild("igscrates");
        boolean enabled = "enabled".equals(System.getenv("IGS_CRATES_PLAY"));
        var play = root == null ? null : root.getChild("play");
        ck("player commands require explicit opt-in and reject detached operators",
            enabled ? play != null && !play.canUse(unowned) && noExecution(nativeD,"igscrates play inbox",unowned)
                && play.getChildren().stream().map(x->x.getName()).collect(java.util.stream.Collectors.toSet())
                    .equals(Set.of("inbox","open","physical","withdraw","claim")) : play == null);
        var browse=root==null?null:root.getChild("browse");
        ck("direct dedicated Forge handler binds a single command root with seven browse children",
            root!=null&&browse!=null&&root.getChildren().size()==(enabled?2:1)&&
            browse.getChildren().stream().map(x->x.getName()).collect(java.util.stream.Collectors.toSet()).equals(Set.of("list","preview","milestones","status","reload","validate","keys")));
        ck("exact production callback predicate fails closed without a stock player, even when the detached console has level 4",
            !root.canUse(unowned)&&!browse.canUse(unowned)&&noExecution(nativeD,"igscrates browse list",unowned)
            &&nativeD.getCompletionSuggestions(nativeD.parse("igscr",unowned)).join().getList().stream().noneMatch(x->"igscrates".equals(x.getText())));
        CratesServerModule.registerReadOnly(browser,new RegisterCommandsEvent(nativeD,Commands.CommandSelection.DEDICATED,context));
        ck("duplicate direct Forge event handling cannot add new owners, children, command aliases or grant hooks",
            nativeD.getRoot().getChild("igscrates")==root&&root.getChild("browse")==browse&&root.getChildren().size()==(enabled?2:1)
            &&nativeD.getRoot().getChild("crates")==null&&browse.getChild("open")==null);
        var other=new CommandDispatcher<CommandSourceStack>();
        other.register(LiteralArgumentBuilder.<CommandSourceStack>literal("igscrates").executes(x->41)
                .then(LiteralArgumentBuilder.<CommandSourceStack>literal("other_owner").executes(x->42)));
        CratesServerModule.registerReadOnly(browser,new RegisterCommandsEvent(other,Commands.CommandSelection.DEDICATED,context));
        var foreign=other.getRoot().getChild("igscrates");
        ck("earlier foreign owner remains unchanged when exact dedicated Forge handler receives the concrete event",
            foreign!=null&&foreign.getChildren().size()==1&&foreign.getChild("browse")==null
            &&other.execute("igscrates",unowned)==41&&other.execute("igscrates other_owner",unowned)==42&&other.getRoot().getChild("crates")==null);
    }
    private static boolean noExecution(CommandDispatcher<CommandSourceStack> d,String s,CommandSourceStack source){
        try{return d.execute(s,source)==0;}catch(CommandSyntaxException e){return true;}
    }
}
