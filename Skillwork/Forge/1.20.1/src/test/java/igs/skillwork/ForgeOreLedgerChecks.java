// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.*;

/** Uses only an isolated TLS database. Synthetic site inputs, not a player/world simulation. */
public final class ForgeOreLedgerChecks {
    private static final UUID OWNER=new UUID(0,311),OTHER=new UUID(0,312);
    private static final String OVER="minecraft:overworld",NETHER="minecraft:the_nether";
    private static final GatheringCatalog.Ore[] ROWS=GatheringCatalog.Ore.values();
    static XpStore.Award at(GatheringCatalog.Ore row,UUID owner){
        return ForgeTimberCredit.ore(row.ordinal()<16?OVER:NETHER,95317622L+row.ordinal(),owner,row);
    }
    static void ck(String s,boolean ok){if(!ok)throw new AssertionError(s);System.out.println("PASS F120-ORE-SQL "+s);}
    public static void main(String[] args)throws Exception{
        try(var s=ForgeLedgerChecks.open()){
            if(args.length==1&&args[0].equals("first")){
                ck("starts from empty disposable database",s.revision()==0&&s.balance(OWNER,XpStore.Skill.MINING)==0);
                long rev=0,xp=0;
                for(var ore:ROWS){
                    var a=at(ore,OWNER);var z=s.award(rev,a);xp+=ore.xp;rev++;
                    ck(ore.id()+" admitted: unique revision, exact owner mining delta and cumulative balance",
                         a.player().equals(OWNER)&&a.skill()==XpStore.Skill.MINING&&a.delta()==ore.xp&&z.outcome()==XpStore.Outcome.APPLIED&&z.revision()==rev&&s.balance(OWNER,XpStore.Skill.MINING)==xp);
                }
                ck("catalog subtotal exactly 29,527 across nineteen positions",rev==19&&xp==29527);
                ck("other actor cannot claim already committed coal",s.award(rev,at(ROWS[0],OTHER)).outcome()==XpStore.Outcome.CONFLICT&&s.balance(OTHER,XpStore.Skill.MINING)==0);
                var otherSkill=ForgeTimberCredit.award(OVER,95317622L,OWNER,70);
                ck("same-site timber and ore use identical receipt; changed skill denied",at(ROWS[0],OWNER).event().equals(otherSkill.event())&&s.award(rev,otherSkill).outcome()==XpStore.Outcome.CONFLICT);
                var newSite=ForgeTimberCredit.ore(NETHER,95317622L,OWNER,ROWS[0]);
                ck("dimension separates sites; stale writer cannot acquire new one",!newSite.event().equals(at(ROWS[0],OWNER).event())&&s.award(0,newSite).outcome()==XpStore.Outcome.STALE);
                ck("old award cannot mutate quantity",s.award(rev,ForgeTimberCredit.ore(OVER,95317622L,OWNER,ROWS[1])).outcome()==XpStore.Outcome.CONFLICT&&s.revision()==rev);
                ck("non-mining skills untouched",Arrays.stream(XpStore.Skill.values()).filter(k->k!=XpStore.Skill.MINING).allMatch(k->safelyZero(s,k)));
            }else if(args.length==1&&args[0].equals("after")){
                ck("crash-recovered owner and revision",s.balance(OWNER,XpStore.Skill.MINING)==29527&&s.revision()==19);
                for(var ore:ROWS){var z=s.award(0,at(ore,OWNER));ck(ore.id()+" replay after crash cannot add XP",z.outcome()==XpStore.Outcome.REPLAY&&z.revision()==19);}
                ck("zero extra rows or XP for competing actor after all replays",s.revision()==19&&s.balance(OTHER,XpStore.Skill.MINING)==0&&s.balance(OWNER,XpStore.Skill.MINING)==29527);
            }else throw new IllegalArgumentException("first|after");
        }
    }
    static boolean safelyZero(XpStore s,XpStore.Skill k){try{return s.balance(OWNER,k)==0;}catch(java.sql.SQLException e){throw new IllegalStateException(e);}}
}
