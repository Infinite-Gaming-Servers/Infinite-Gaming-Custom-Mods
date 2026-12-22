package dev.igs.crates;
import net.minecraftforge.fml.loading.VersionInfo;

public final class LaunchGuard {
    public static final String FORGE="47.4.23",GAME="1.20.1",GROUP="net.minecraftforge",MCP="20230612.114412";
    private LaunchGuard(){}
    public static boolean exact(VersionInfo v,int runtimeFeature){
        return runtimeFeature==17&&v!=null&&FORGE.equals(v.forgeVersion())&&GAME.equals(v.mcVersion())
            &&GROUP.equals(v.forgeGroup())&&MCP.equals(v.mcpVersion());
    }
    public static void require(VersionInfo v,int runtimeFeature,boolean legacyBrowser){
        if(legacyBrowser||!exact(v,runtimeFeature))
            throw new IllegalStateException("Crates read-only module requires the exact qualified Forge platform and sole browser owner.");
    }
}
