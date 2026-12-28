package rtg.mixins;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class RtgCoreMixinPlugin implements IMixinConfigPlugin {
    private final boolean externalLighting = hasExternalLightingEngine();
    private final boolean extendedHeight = hasExtendedWorldHeight();

    public static boolean hasExternalLightingEngine() {
        ClassLoader loader = RtgCoreMixinPlugin.class.getClassLoader();
        return loader.getResource("dev/redstudio/alfheim/asm/AlfheimPlugin.class") != null
                || loader.getResource("me/jellysquid/mods/phosphor/core/PhosphorFMLSetupHook.class") != null
                || loader.getResource("org/embeddedt/phosphor/core/PhosphorFMLSetupHook.class") != null;
    }

    public static boolean hasExtendedWorldHeight() {
        ClassLoader loader = RtgCoreMixinPlugin.class.getClassLoader();
        return loader.getResource("xy177/farmersfuturedelight/bootstrap/FFDEarlyTweaker.class") != null
                || loader.getResource("io/github/opencubicchunks/cubicchunks/core/asm/coremod/CubicChunksCoreMod.class") != null;
    }

    static boolean shouldApplyCoreMixin(String mixinClassName, boolean externalLighting, boolean extendedHeight) {
        if (!externalLighting && !extendedHeight) return true;
        return !"rtg.mixins.core.WorldLightMixin".equals(mixinClassName)
                && !"rtg.mixins.core.WorldLightAccess".equals(mixinClassName)
                && !"rtg.mixins.core.ChunkCheckLightMixin".equals(mixinClassName);
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return shouldApplyCoreMixin(mixinClassName, externalLighting, extendedHeight);
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
