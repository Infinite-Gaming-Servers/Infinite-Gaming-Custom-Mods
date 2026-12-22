package dev.igs.crates.forgewitness;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.snakeyaml.engine.v2.api.*;
import org.snakeyaml.engine.v2.api.lowlevel.Parse;
import org.snakeyaml.engine.v2.events.Event;
import org.snakeyaml.engine.v2.events.NodeEvent;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;

/** Standalone, read-only reviewer of one copied upstream key definition. No writer, gameplay registration or issuance changes. */
final class PhysicalKeyDiagnostic {
    private static final int BOUND=8*1024, LEGACY=3465, MODERN=4556;
    private static final Set<String> ROOT=Set.of("Name","Virtual","Item","ItemData","ItemStackable");
    private static final LoadSettings YAML=LoadSettings.builder().setCodePointLimit(BOUND).setAllowDuplicateKeys(false)
        .setAllowRecursiveKeys(false).setMaxAliasesForCollections(0).build();
    private static final String ID="(minecraft:[a-z0-9_/.-]{1,48})";
    private static final Pattern OLD=Pattern.compile("\\{\\s*(?:id\\s*:\\s*\""+ID+"\"\\s*,\\s*Count\\s*:\\s*1b|Count\\s*:\\s*1b\\s*,\\s*id\\s*:\\s*\""+ID+"\")\\s*}");
    private static final Pattern MOD=Pattern.compile("\\{\\s*(?:id\\s*:\\s*\""+ID+"\"(?:\\s*,\\s*count\\s*:\\s*1)?|count\\s*:\\s*1\\s*,\\s*id\\s*:\\s*\""+ID+"\")\\s*}");
    enum State { INVALID_COPY, NOT_PHYSICAL, DEPRECATED_COSMETIC_REQUIRES_REVIEW, FALLBACK_CARRIER_UNAVAILABLE,
        PROVIDER_REQUIRES_REVIEW, VERSION_REQUIRES_REVIEW, STACK_PAYLOAD_REQUIRES_REVIEW, NATIVE_CARRIER_UNAVAILABLE,
        STACK_POLICY_UNREPRESENTABLE, NATIVE_TEMPLATE_ONLY }
    record Result(State state,String carrier,Integer nativeMaxStack,Boolean sourceStackable) {
        boolean canIssue(){return false;}
    }
    private PhysicalKeyDiagnostic(){}
    private static Result no(State state){return new Result(state,null,null,null);}
    private static BasicFileAttributes attr(Path path)throws IOException {
        return Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
    }
    static Result copied(Path input){
        try {
            Path p=input.toAbsolutePath().normalize();var original=attr(p);
            if(!p.toRealPath().equals(p)||!original.isRegularFile()||!p.getFileName().toString().endsWith(".yml")
                ||original.fileKey()==null||original.size()<=0||original.size()>BOUND)return no(State.INVALID_COPY);
            try(var in=Files.newInputStream(p,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
                byte[] data=in.readNBytes(BOUND+1);var after=attr(p);
                if(data.length>BOUND||data.length!=original.size()||!original.fileKey().equals(after.fileKey())||
                    original.size()!=after.size()||!original.lastModifiedTime().equals(after.lastModifiedTime()))return no(State.INVALID_COPY);
                return inspect(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString());
            }
        }catch(IOException|RuntimeException bad){return no(State.INVALID_COPY);}
    }
    private static boolean acceptableShape(String input){
        if(input==null||input.isBlank()||input.length()>BOUND)return false;
        int docs=0,events=0,depth=0;
        for(var e:new Parse(YAML).parseString(input)){
            if(++events>128||e.getEventId()==Event.ID.Alias||e instanceof NodeEvent n&&n.getAnchor().isPresent())return false;
            switch(e.getEventId()){
                case DocumentStart->{if(++docs!=1)return false;}
                case MappingStart,SequenceStart->{if(++depth>6)return false;}
                case MappingEnd,SequenceEnd->depth--;
                default->{}
            }
        }
        return docs==1&&depth==0;
    }
    @SuppressWarnings("deprecation") // Verified official detached 1.20.1 target registry; no Forge game lifecycle is active.
    static Result inspect(String input){
        try {
            if(!acceptableShape(input))return no(State.INVALID_COPY);
            if(!(new Load(YAML).loadFromString(input) instanceof Map<?,?> m)||!ROOT.containsAll(m.keySet())
                ||!(m.get("Virtual") instanceof Boolean virtual))return no(State.INVALID_COPY);
            if(m.containsKey("Name")&&(!(m.get("Name") instanceof String name)||name.length()>96))return no(State.INVALID_COPY);
            if(m.containsKey("ItemStackable")&&!(m.get("ItemStackable") instanceof Boolean))return no(State.INVALID_COPY);
            boolean stackable=!m.containsKey("ItemStackable")||Boolean.TRUE.equals(m.get("ItemStackable"));
            if(virtual)return no(State.NOT_PHYSICAL);
            if(m.containsKey("Item"))
                return no(m.containsKey("ItemData")?State.INVALID_COPY:State.DEPRECATED_COSMETIC_REQUIRES_REVIEW);
            if(!m.containsKey("ItemData")){
                // Upstream's load fallback is trial_key, not the in-editor createKey hook template.
                return new Result(State.FALLBACK_CARRIER_UNAVAILABLE,MixedQuote.CARRIER,null,stackable);
            }
            if(!(m.get("ItemData") instanceof Map<?,?> data)||!data.keySet().equals(Set.of("Provider","Data")))return no(State.INVALID_COPY);
            if(!"vanilla".equals(data.get("Provider")))return no(State.PROVIDER_REQUIRES_REVIEW);
            if(!(data.get("Data") instanceof Map<?,?> encoded)||!encoded.keySet().equals(Set.of("DataVersion","Value")))return no(State.INVALID_COPY);
            if(!(encoded.get("DataVersion") instanceof Integer version)||version!=LEGACY&&version!=MODERN)return no(State.VERSION_REQUIRES_REVIEW);
            if(!(encoded.get("Value") instanceof String text)||text.length()>160)return no(State.STACK_PAYLOAD_REQUIRES_REVIEW);
            var match=(version==LEGACY?OLD:MOD).matcher(text);
            if(!match.matches())return no(State.STACK_PAYLOAD_REQUIRES_REVIEW);
            String material=match.group(1)!=null?match.group(1):match.group(2);
            var loc=ResourceLocation.tryParse(material);
            if(loc==null||!BuiltInRegistries.ITEM.containsKey(loc))return new Result(State.NATIVE_CARRIER_UNAVAILABLE,material,null,stackable);
            // Detached codec-only validation of exact uncustomized scalar selection; no DataFixer, mint, PDC transfer or converted output.
            var expected=new CompoundTag();expected.putString("id",material);expected.putByte("Count",(byte)1);
            var nativeItem=ItemStack.of(expected);
            if(nativeItem.isEmpty()||nativeItem.getCount()!=1||!expected.equals(nativeItem.save(new CompoundTag())))
                return new Result(State.NATIVE_CARRIER_UNAVAILABLE,material,null,stackable);
            int cap=nativeItem.getMaxStackSize();
            return new Result(!stackable&&cap>1?State.STACK_POLICY_UNREPRESENTABLE:State.NATIVE_TEMPLATE_ONLY,material,cap,stackable);
        }catch(YamlEngineException|IllegalArgumentException bad){return no(State.INVALID_COPY);}
    }
}
