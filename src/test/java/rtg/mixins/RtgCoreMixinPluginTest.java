package rtg.mixins;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static rtg.mixins.RtgCoreMixinPlugin.shouldApplyCoreMixin;

class RtgCoreMixinPluginTest {
    @Test
    void lightingMixinsRequireVanillaLightingAndHeight() {
        String[] lightingMixins = {
                "rtg.mixins.core.WorldLightMixin",
                "rtg.mixins.core.WorldLightAccess",
                "rtg.mixins.core.ChunkCheckLightMixin"
        };
        for (String mixin : lightingMixins) {
            assertTrue(shouldApplyCoreMixin(mixin, false, false), "Vanilla " + mixin);
            assertFalse(shouldApplyCoreMixin(mixin, true, false), "Alfheim " + mixin);
            assertFalse(shouldApplyCoreMixin(mixin, false, true), "FFD " + mixin);
            assertFalse(shouldApplyCoreMixin(mixin, true, true), "Alfheim and FFD " + mixin);
        }
    }

    @Test
    void otherCoreMixinsStayEnabledInEveryConfiguration() {
        String[] otherMixins = {
                "rtg.mixins.core.BiomeDecoratorMixin",
                "rtg.mixins.core.BlockStateContainerAccess",
                "rtg.mixins.core.ChunkGetBiomeMixin",
                "rtg.mixins.core.ChunkPopulateAccess",
                "rtg.mixins.core.ChunkPrimerAccess",
                "rtg.mixins.core.ChunkProviderServerPopulationMixin",
                "rtg.mixins.core.ChunkStorageAccess",
                "rtg.mixins.core.ExtendedBlockStorageAccess",
                "rtg.mixins.core.WorldDecorationMixin",
                "rtg.mixins.core.WorldGenMinableMixin"
        };
        for (String mixin : otherMixins) {
            assertTrue(shouldApplyCoreMixin(mixin, false, false), "Vanilla " + mixin);
            assertTrue(shouldApplyCoreMixin(mixin, true, false), "Alfheim " + mixin);
            assertTrue(shouldApplyCoreMixin(mixin, false, true), "FFD " + mixin);
            assertTrue(shouldApplyCoreMixin(mixin, true, true), "Alfheim and FFD " + mixin);
        }
    }
}
