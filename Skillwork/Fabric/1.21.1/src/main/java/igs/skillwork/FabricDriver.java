// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.HexFormat;

/** The unchanged, replaceable vendor JAR is private, digest-checked and never flattened. */
final class FabricDriver {
    private static final String NAME="mariadb-java-client-3.5.11.jar";
    private static final String SHA="42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4";
    private static Driver loaded;
    static synchronized Driver driver() throws SQLException{
        if(loaded!=null)return loaded;
        try{
            var d=Files.createTempDirectory("skillwork-driver-",PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            d.toFile().deleteOnExit();
            var p=d.resolve(NAME);
            try(var stream=FabricDriver.class.getResourceAsStream("/vendor/"+NAME)){
                if(stream==null)throw new IOException("Missing pinned driver");
                Files.copy(stream,p);
            }
            p.toFile().deleteOnExit();
            try(var stream=Files.newInputStream(p)){
                var h=MessageDigest.getInstance("SHA-256");
                byte[] buffer=new byte[32768];
                for(int n;(n=stream.read(buffer))!=-1;)h.update(buffer,0,n);
                if(!SHA.equals(HexFormat.of().formatHex(h.digest())))throw new IOException("Unexpected driver package");
            }
            var cl=new URLClassLoader(new URL[]{p.toUri().toURL()},ClassLoader.getPlatformClassLoader());
            try{loaded=Class.forName("org.mariadb.jdbc.Driver",true,cl).asSubclass(Driver.class).getDeclaredConstructor().newInstance();}
            catch(Exception invalid){cl.close();throw invalid;}
            return loaded;
        }catch(Exception e){throw new SQLException("MariaDB Connector/J is unavailable","08001",e);}
    }
    private FabricDriver(){}
}
