// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

/** Reads a single owner's committed Woodcutting balance in a pinned realm, without requesting a writer lease. */
public final class CommittedRead {
    private final String host,schema,user,password;private final int port;private final Path ca;private final UUID world;
    public CommittedRead(String host,int port,String schema,String user,String password,Path ca,UUID world){
        if(host==null||!host.matches("[A-Za-z0-9](?:[A-Za-z0-9.-]{0,251}[A-Za-z0-9])?")
            ||port<1||port>65535||schema==null||!schema.matches("[A-Za-z][A-Za-z0-9_]{0,63}")
            ||user==null||user.isBlank()||password==null||password.isEmpty()||ca==null||ca.toString().isBlank()||world==null)
            throw new IllegalArgumentException("Invalid read-only MariaDB settings");
        this.host=host;this.port=port;this.schema=schema;this.user=user;this.password=password;this.ca=ca;this.world=world;
    }
    private static byte[] bytes(UUID id){return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();}
    public long woodcutting(UUID owner)throws SQLException{
        Objects.requireNonNull(owner);
        Properties p=new Properties();p.setProperty("user",user);p.setProperty("password",password);p.setProperty("sslMode","verify-full");
        p.setProperty("serverSslCert",ca.toAbsolutePath().toString());p.setProperty("connectTimeout","2000");p.setProperty("socketTimeout","2000");
        Driver driver;
        try{driver=(Driver)Class.forName("org.mariadb.jdbc.Driver",true,getClass().getClassLoader()).getDeclaredConstructor().newInstance();}
        catch(ReflectiveOperationException|ClassCastException e){throw new SQLException("MariaDB driver unavailable","08001",e);}
        try(var c=driver.connect("jdbc:mariadb://"+host+":"+port+"/"+schema,p)){
            if(c==null)throw new SQLException("MariaDB endpoint unavailable");
            try(var s=c.createStatement();var r=s.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")){
                if(!r.next()||r.getString(2)==null||r.getString(2).isBlank())throw new SQLException("TLS not established");
            }
            try(var s=c.createStatement();var r=s.executeQuery("SELECT VERSION()")){
                if(!r.next()||!r.getString(1).contains("MariaDB"))throw new SQLException("MariaDB required");
            }
            try(var s=c.createStatement()){s.execute("START TRANSACTION READ ONLY");}
            try(var q=c.prepareStatement("SELECT w.revision,COALESCE(x.xp,0) FROM skillwork_world w LEFT JOIN skillwork_xp x ON x.world=w.world AND x.player=? AND x.skill=2 WHERE w.world=?")){
                q.setBytes(1,bytes(owner));q.setBytes(2,bytes(world));q.setQueryTimeout(2);
                try(var r=q.executeQuery()){
                    if(!r.next()||r.getLong(1)<0)throw new SQLException("Unknown or invalid database world");
                    long xp=r.getLong(2);if(r.wasNull()||xp<0||r.next())throw new SQLException("Invalid owner snapshot");return xp;
                }
            }finally{try(var s=c.createStatement()){s.execute("ROLLBACK");}}
        }
    }
}
