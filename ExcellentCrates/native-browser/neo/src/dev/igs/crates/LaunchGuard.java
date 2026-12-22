package dev.igs.crates;

import net.neoforged.fml.loading.VersionInfo;

/** Maven can normalize aliases; exact stock canonical NeoForge/FML/Minecraft/NeoForm spellings are also required. */
public final class LaunchGuard {
    public static final String NEOFORGE="21.1.250", FML="4.0.44", GAME="1.21.1", NEOFORM="20240808.144430";
    private LaunchGuard(){}
    public static boolean exact(VersionInfo v,int runtimeFeature){
        return runtimeFeature==21&&v!=null&&NEOFORGE.equals(v.neoForgeVersion())&&FML.equals(v.fmlVersion())
            &&GAME.equals(v.mcVersion())&&NEOFORM.equals(v.neoFormVersion());
    }
    public static void require(VersionInfo v,int runtimeFeature){
        if(!exact(v,runtimeFeature))throw new IllegalStateException("Read-only Crates requires its exact qualified NeoForge platform.");
    }
}
