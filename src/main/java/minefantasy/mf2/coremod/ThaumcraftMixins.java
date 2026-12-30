package minefantasy.mf2.coremod;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.relauncher.FMLLaunchHandler;

@LateMixin
public final class ThaumcraftMixins implements ILateMixinLoader {

    @Override
    public String getMixinConfig() {
        return "mixins.minefantasy2.thaumcraft.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        if (FMLLaunchHandler.side().isClient() && loadedMods.contains("Thaumcraft")) {
            return Collections.singletonList("BeamPowerMixin");
        }
        return Collections.emptyList();
    }
}
