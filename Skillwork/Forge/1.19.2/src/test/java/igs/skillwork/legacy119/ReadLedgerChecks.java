// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
public final class ReadLedgerChecks {
    static String e(String k){return System.getenv("SK_FIXTURE_"+k);}
    static final UUID WORLD=UUID.fromString("00000000-0000-4000-8000-000000000031"),ALT=UUID.fromString("00000000-0000-4000-8000-000000000032");
    static final UUID ONE=new UUID(0,1),TWO=new UUID(0,2);
    static CommittedRead reader(UUID realm){return new CommittedRead("127.0.0.1",Integer.parseInt(e("PORT")),e("SCHEMA"),e("USER"),e("PASSWORD"),Path.of(e("CA")),realm);}
    static void ck(String n,boolean b){if(!b)throw new AssertionError(n);System.out.println("PASS READ119 "+n);}
    public static void main(String[] args)throws Exception{
        if(!e("SCHEMA").startsWith("skillwork_fixture_"))throw new AssertionError();
        if(args[0].equals("first")){
            var r=reader(WORLD);ck("synthetic owner sees woodcutting only, not mining",r.woodcutting(ONE)==70);
            ck("second owner's XP is not pooled",r.woodcutting(TWO)==90);
            ck("the same actor in a second scoped world sees only that world's XP",reader(ALT).woodcutting(ONE)==140);
            ck("unknown owner in provisioned world returns zero",r.woodcutting(new UUID(0,98))==0);
            try{reader(new UUID(0,99)).woodcutting(ONE);throw new AssertionError();}catch(SQLException expected){ck("unprovisioned world is unavailable, not a zero balance",true);}
            try{new CommittedRead("localhost",1,"not_a_schema?x","x","x",Path.of("."),WORLD);throw new AssertionError();}
            catch(IllegalArgumentException expected){ck("connection option cannot be smuggled in schema",true);}
            try{new CommittedRead("127.0.0.1",Integer.parseInt(e("PORT")),e("SCHEMA"),e("USER"),e("PASSWORD"),Path.of(e("BADCERT")),WORLD).woodcutting(ONE);throw new AssertionError();}
            catch(SQLException expected){ck("untrusted TLS certificate cannot open profile",true);}
            var pool=Executors.newFixedThreadPool(4);try{
                var fs=new ArrayList<Future<Long>>();for(int i=0;i<8;i++){var id=i%2==0?ONE:TWO;fs.add(pool.submit(()->r.woodcutting(id)));}
                for(int i=0;i<fs.size();i++)if(fs.get(i).get(10,TimeUnit.SECONDS)!=(i%2==0?70:90))throw new AssertionError();
                ck("concurrent owner lookups retain isolation",true);
            }finally{pool.shutdownNow();}
        }else if(args[0].equals("after")){
            ck("same database after crash supplies the original owner amount",reader(WORLD).woodcutting(ONE)==70);
            ck("post-recovery second world and absent account remain scoped",reader(ALT).woodcutting(ONE)==140&&reader(ALT).woodcutting(TWO)==0);
        }else throw new AssertionError();
    }
}
