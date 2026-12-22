package dev.igs.crates.forgewitness;

import java.io.*;
import java.util.UUID;
import static dev.igs.crates.forgewitness.MixedQuote.Mode;
import static dev.igs.crates.forgewitness.MixedTiming.Pin;

/** Read-only, exact studied current owner-reviewed mixed wire recipe, not a selector. */
record MixedQuote(UUID owner,UUID attempt,UUID lease,Mode mode,long generation,UUID prior,UUID serial,
        int award,int count,String base,String other,Pin pin){
        MixedQuote{
            if(owner==null||attempt==null||lease==null||mode==null||pin==null||generation<1||generation>64||(generation==1)!=(prior==null)
                ||owner.equals(attempt)||owner.equals(lease)||attempt.equals(lease)||attempt.equals(prior)||award<0||award>35||award==ITEM_SLOT||award==KEY_SLOT||!hash(base)||!hash(other))
                throw new IllegalArgumentException("Malformed bounded mixed quote");
            if(switch(mode){
                case FREE_VIRTUAL->serial!=null||count!=0;
                case ITEM_COST->serial!=null||count<TAKE||count>64;
                case ISSUED_KEY->serial==null||count!=1;
            })throw new IllegalArgumentException("Wrong mixed-mode native basis");
        }
    enum Mode {FREE_VIRTUAL, ITEM_COST, ISSUED_KEY}
    static final String CARRIER="minecraft:trial_key", IRON="minecraft:iron_ingot";
    static final String CATEGORY="fixture-issued-gold", FORMAT="igs.fixture.issued.v1", ORIGIN="PRIVATE_FIXTURE_SERVER";
    static final int TAKE=3, ITEM_SLOT=0, KEY_SLOT=3;
    static final String REALM=FreeQuote.REALM,EPOCH=FreeQuote.EPOCH;
    static boolean hash(String s){return s!=null&&s.matches("[a-f0-9]{64}");}

        int debit(){return switch(mode){case FREE_VIRTUAL->-1;case ITEM_COST->ITEM_SLOT;case ISSUED_KEY->KEY_SLOT;};}
        String item(){return pin.item();}
        int reward(){return pin.quantity();}
        String scopeHash(){return digest(false);}
        String binding(){return digest(true);}
        private String digest(boolean reviewed){
            try{
                var b=new ByteArrayOutputStream();
                try(var d=new DataOutputStream(b)){
                    d.writeUTF(reviewed?"igs.lab.weighted-native-custody.timer-v2":"igs.lab.weighted-native-draft.timer-v2");d.writeUTF(mode.name());d.write(FreeQuote.id(owner));d.write(FreeQuote.id(attempt));d.write(FreeQuote.id(lease));
                    d.writeUTF(REALM);d.writeUTF(EPOCH);d.writeLong(generation);d.writeBoolean(prior!=null);if(prior!=null)d.write(FreeQuote.id(prior));
                    d.writeInt(debit());d.writeInt(count);d.writeInt(award);
                    if(reviewed)d.writeUTF(pin.wire());
                    switch(mode){
                        case FREE_VIRTUAL->d.writeUTF("normal");
                        case ITEM_COST->{d.writeUTF(IRON);d.writeInt(TAKE);}
                        case ISSUED_KEY->{d.write(FreeQuote.id(serial));d.writeUTF(CARRIER);d.writeUTF(CATEGORY);d.writeUTF(FORMAT);d.writeUTF(ORIGIN);}
                    }
                    d.writeUTF(base);d.writeUTF(other);
                }
                return FreeQuote.sha(b.toByteArray());
            }catch(IOException bad){throw new IllegalStateException(bad);}
        }
}
