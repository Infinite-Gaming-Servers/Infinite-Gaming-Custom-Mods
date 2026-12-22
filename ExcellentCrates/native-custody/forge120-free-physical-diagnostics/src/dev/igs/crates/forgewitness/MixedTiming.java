package dev.igs.crates.forgewitness;

import java.io.*;
import java.time.*;
import java.util.*;
import static dev.igs.crates.forgewitness.MixedQuote.*;

final class MixedTiming {
    private static final Set<String> ITEMS=Set.of("minecraft:gold_ingot","minecraft:emerald","minecraft:diamond");
    static final Window EMPTY=new Window(0,0);
    record Window(long until,int streak){
        Window{
            if(until< -1||streak<0||streak>100000||until==0&&streak!=0)throw new IllegalArgumentException("Invalid fixed window");
        }
        Window at(long ms){return until>0&&ms>until?EMPTY:this;}
    }
    record Fixed(int amount,int seconds){
        Fixed{
            if(amount<1||amount>99999||seconds==0||seconds< -1||seconds>2592000)throw new IllegalArgumentException("Unsupported opening period");
        }
        Window finish(Window original,long ms){
            // Pinned AbstractOpening: increase first, then isOnCooldown may reset expired streak; if inactive create future timestamp.

            if(seconds== -1){
                if(original.until()>0)throw new IllegalArgumentException("Changed opening period family");
                return new Window(-1,Math.addExact(original.streak(),1));
            }
            if(original.until()== -1)throw new IllegalArgumentException("Changed opening period family");
            if(original.until()==0)return new Window(Math.addExact(ms,seconds*1000L),1);
            if(ms>original.until())return new Window(Math.addExact(ms,seconds*1000L),0);
            return new Window(original.until(),Math.addExact(original.streak(),1));
        }
    }

    record Daily(String zone){
        Daily{
            if(zone==null||!(zone.equals("-")||zone.length()<=64&&ZoneId.getAvailableZoneIds().contains(zone)))
                throw new IllegalArgumentException("Unrecognized configured IANA timezone");
        }
        boolean active(){return !zone.equals("-");}
        long next(long completion){
            if(!active())return 0;
            if(completion<=0)throw new IllegalArgumentException("Invalid recorded daily time");
            var where=ZoneId.of(zone);
            // Exactly the pinned LimitValues -> TimeUtil conversion, not a fixed 24-hour duration.
            var day=Instant.ofEpochMilli(completion).atZone(where).toLocalDate().plusDays(1);
            return LocalDateTime.of(day,LocalTime.MIDNIGHT).atZone(where).toInstant().toEpochMilli();
        }
        boolean held(long due,long time){return active()&&due>0&&time<=due;}
    }
    record Pin(String digest,String tier,String name,String item,int quantity,long chosen,Fixed kind,Window before,Daily daily,long previousDue){
        Pin{
            if(digest==null||!digest.matches("[a-f0-9]{64}")||!token(tier)||!token(name)||!ITEMS.contains(item)
                ||quantity<1||quantity>64||chosen<1||kind==null||before==null||!before.equals(before.at(chosen))
                ||before.streak()>=kind.amount()||kind.seconds()== -1&&before.until()>0||kind.seconds()>0&&before.until()== -1
                ||daily==null||previousDue<0||!daily.active()&&previousDue!=0||daily.held(previousDue,chosen))throw new IllegalArgumentException("Malformed planned weighted pick");
        }
        String wire(){return String.join("|",digest,tier,name,item,""+quantity,""+chosen,""+kind.amount(),""+kind.seconds(),""+before.until(),""+before.streak(),daily.zone(),""+previousDue);}
        static Pin parse(String row){
            var x=row.split("\\|",-1);
            if(x.length!=12)throw new IllegalArgumentException("Malformed stored pin");
            var p=new Pin(x[0],x[1],x[2],x[3],Integer.parseInt(x[4]),Long.parseLong(x[5]),new Fixed(Integer.parseInt(x[6]),Integer.parseInt(x[7])),
                new Window(Long.parseLong(x[8]),Integer.parseInt(x[9])),new Daily(x[10]),Long.parseLong(x[11]));
            if(!p.wire().equals(row))throw new IllegalArgumentException("Noncanonical pin");
            return p;
        }
    }
    static boolean token(String s){return s!=null&&s.matches("[a-z][a-z0-9_-]{0,31}");}
    private MixedTiming(){}
}
