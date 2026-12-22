// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Only a TLS-protected, throwaway schema on loopback is accepted. No game or release claim. */
public final class ForgeLedgerChecks {
    static final UUID OAK=new UUID(0,11), BIRCH=new UUID(0,12);
    static final String DIM="minecraft:overworld";
    static final long A=-12345000090L,B=42000045L;
    static String env(String k){return System.getenv("SK_FIXTURE_"+k);}
    static XpStore open()throws SQLException {
        if(env("SCHEMA")==null||!env("SCHEMA").matches("skillwork_fixture_[A-Za-z0-9_]+"))throw new IllegalArgumentException("Not a throwaway schema");
        return XpStore.open("127.0.0.1",Integer.parseInt(env("PORT")),env("SCHEMA"),Path.of(env("CA")),env("USER"),env("PASSWORD"),UUID.fromString(env("WORLD")));
    }
    static void ck(String n,boolean ok){if(!ok)throw new AssertionError(n);System.out.println("PASS F120-DB "+n);}
    static XpStore.Award oak(){return ForgeTimberCredit.award(DIM,A,OAK,70);}
    static XpStore.Award birch(){return ForgeTimberCredit.award(DIM,B,BIRCH,90);}
    static long balance(AwardWorker worker,UUID who)throws Exception{
        var out=new CompletableFuture<Long>();
        if(!worker.balance(who,XpStore.Skill.WOODCUTTING,out::complete))throw new AssertionError("Balance not queued");
        return out.get(5,TimeUnit.SECONDS);
    }
    static XpStore.Result apply(AwardWorker w,XpStore.Award award,AtomicLong callbackThread)throws Exception{
        var out=new CompletableFuture<XpStore.Result>();
        if(!w.submit(award,(a,r)->{callbackThread.set(Thread.currentThread().getId());out.complete(r);}))
            throw new AssertionError("Award not queued");
        return out.get(5,TimeUnit.SECONDS);
    }
    static AwardWorker.Ledger ledger()throws SQLException{
        var s=open();return new AwardWorker.Ledger(){
            public long revision()throws SQLException{return s.revision();}
            public XpStore.Result award(long r,XpStore.Award a)throws SQLException{return s.award(r,a);}
            public long balance(UUID p,XpStore.Skill k)throws SQLException{return s.balance(p,k);}
            public Map<XpStore.Skill,Long> balances(UUID p)throws SQLException{return s.balances(p);}
            public void close()throws SQLException{s.close();}
        };
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new AssertionError("first or after");
        if(args[0].equals("first")){
            var failures=new AtomicInteger();var workerThread=new AtomicLong(-1);
            try(var worker=new AwardWorker(ForgeLedgerChecks::ledger,e->failures.incrementAndGet(),256)){
                for(int i=0;i<500&&!worker.isReady();i++)Thread.sleep(10);
                ck("new Forge writer actually opens a signed TLS MariaDB session",worker.isReady());
                boolean denied=false;try(var duplicate=open()){throw new AssertionError("second writer admitted");}catch(SQLException expected){denied=true;}
                ck("same world excludes a competing writer",denied);
                ck("owner begins with zero committed woodcutting",balance(worker,OAK)==0);
                var r=apply(worker,oak(),workerThread);
                ck("Forge oak reward commits at revision one",r.outcome()==XpStore.Outcome.APPLIED&&r.revision()==1);
                ck("native adapter callback does not run SQL on caller thread",workerThread.get()!=Thread.currentThread().getId());
                var again=apply(worker,oak(),workerThread);
                ck("duplicate site returns replay without increasing balance",again.outcome()==XpStore.Outcome.REPLAY&&again.revision()==1&&balance(worker,OAK)==70);
                var conflictAcks=new AtomicInteger();
                ck("conflicting actor reaches same positional key",worker.submit(ForgeTimberCredit.award(DIM,A,BIRCH,70),(a,z)->conflictAcks.incrementAndGet()));
                ck("conflict creates no second-owner award or acknowledgement",balance(worker,BIRCH)==0&&conflictAcks.get()==0);
                var next=apply(worker,birch(),workerThread);
                ck("fresh birch receipt advances same ledger once",next.outcome()==XpStore.Outcome.APPLIED&&next.revision()==2);
                ck("owner snapshots remain isolated across accepted sites",balance(worker,OAK)==70&&balance(worker,BIRCH)==90&&failures.get()==0);
            }
        }else if(args[0].equals("after")){
            try(var s=open()){
                ck("after daemon crash the Forge ledger recovers exact last revision",s.revision()==2);
                ck("both real committed XP balances survive recovery",s.balance(OAK,XpStore.Skill.WOODCUTTING)==70&&s.balance(BIRCH,XpStore.Skill.WOODCUTTING)==90);
                ck("recovered oak has a receipt, not just a balance",s.award(0,oak()).outcome()==XpStore.Outcome.REPLAY);
                ck("changed species at same site cannot be replayed",s.award(2,ForgeTimberCredit.award(DIM,A,OAK,90)).outcome()==XpStore.Outcome.CONFLICT);
                ck("new site with stale revision is refused",s.award(0,ForgeTimberCredit.award(DIM,B+1,BIRCH,90)).outcome()==XpStore.Outcome.STALE);
                ck("different dimension at original coordinates is a genuinely new site",s.award(2,ForgeTimberCredit.award("minecraft:the_nether",A,BIRCH,70)).outcome()==XpStore.Outcome.APPLIED);
                ck("invalid replay never changes other skill; final owner and revision correct",
                   s.balance(BIRCH,XpStore.Skill.WOODCUTTING)==160&&s.balance(OAK,XpStore.Skill.WOODCUTTING)==70&&s.balance(OAK,XpStore.Skill.MINING)==0&&s.revision()==3);
            }
        }else throw new AssertionError();
    }
}
