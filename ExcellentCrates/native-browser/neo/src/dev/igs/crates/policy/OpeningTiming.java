package dev.igs.crates.policy;

import java.time.*;

/** Source-pinned timing math only. Does not grant or obtain trusted time. */
public final class OpeningTiming {
    private OpeningTiming(){}
    public static final Window EMPTY=new Window(0,0);
    public record Window(long until,int streak){
        public Window{
            if(until< -1||streak<0||streak>100000||until==0&&streak!=0)throw new IllegalArgumentException("Invalid fixed window");
        }
        public Window at(long ms){return until>0&&ms>until?EMPTY:this;}
    }
    public record Fixed(int amount,int seconds){
        public Fixed{
            if(amount<1||amount>99999||seconds==0||seconds< -1||seconds>2592000)throw new IllegalArgumentException("Unsupported opening period");
        }
        public Window finish(Window original,long ms){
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

    public record Daily(String zone){
        public Daily{
            if(zone==null||!(zone.equals("-")||zone.length()<=64&&ZoneId.getAvailableZoneIds().contains(zone)))
                throw new IllegalArgumentException("Unrecognized configured IANA timezone");
        }
        public boolean active(){return !zone.equals("-");}
        public long next(long completion){
            if(!active())return 0;
            if(completion<=0)throw new IllegalArgumentException("Invalid recorded daily time");
            var where=ZoneId.of(zone);
            // Exactly the pinned LimitValues -> TimeUtil conversion, not a fixed 24-hour duration.
            var day=Instant.ofEpochMilli(completion).atZone(where).toLocalDate().plusDays(1);
            return LocalDateTime.of(day,LocalTime.MIDNIGHT).atZone(where).toInstant().toEpochMilli();
        }
        public boolean held(long due,long time){return active()&&due>0&&time<=due;}
    }
}
