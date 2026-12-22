package dev.igs.crates;
import net.minecraftforge.fml.loading.VersionInfo;

public final class LaunchGuard {
    public static final String FORGE="43.5.2",GAME="1.19.2",GROUP="net.minecraftforge",MCP="20220805.130853";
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
