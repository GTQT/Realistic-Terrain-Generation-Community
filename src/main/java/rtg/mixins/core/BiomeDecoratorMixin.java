package rtg.mixins.core;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeDecorator;
import net.minecraft.world.gen.ChunkGeneratorSettings;
import net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraft.world.gen.feature.WorldGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rtg.RTGConfig;
import rtg.api.util.ChunkPopulationQueue;
import rtg.api.util.FastDecoContext;
import rtg.api.util.FastOreContext;

import java.util.Random;

@Mixin(BiomeDecorator.class)
public abstract class BiomeDecoratorMixin {

    @Shadow
    public boolean decorating;

    @Shadow
    public BlockPos chunkPos;

    @Shadow
    public ChunkGeneratorSettings chunkProviderSettings;

    @Shadow
    protected abstract void genDecorations(Biome biomeIn, World worldIn, Random random);

    @Unique
    private String rtgc$cachedOptions;

    @Unique
    private boolean rtgc$cacheReady;

    @WrapMethod(method = "decorate")
    private void rtgc$wrapDecorate(World worldIn, Random random, Biome biome, BlockPos pos,
                                   Operation<Void> original) {
        ChunkPopulationQueue.enterDecoration();
        try {
            if (this.decorating) {
                throw new RuntimeException("Already decorating");
            }
            String options = worldIn.getWorldInfo().getGeneratorOptions();
            if (this.rtgc$cacheReady && this.chunkProviderSettings != null
                    && options != null && options.equals(this.rtgc$cachedOptions)) {
                this.chunkPos = pos;
                this.genDecorations(biome, worldIn, random);
                return;
            }
            original.call(worldIn, random, biome, pos);
            this.rtgc$cachedOptions = options;
            this.rtgc$cacheReady = true;
        } finally {
            ChunkPopulationQueue.exitDecoration();
        }
    }

    @WrapMethod(method = "genDecorations")
    private void rtgc$wrapGenDecorations(Biome biomeIn, World worldIn, Random random,
                                         Operation<Void> original) {
        boolean ownedDecorating = !this.decorating;
        if (ownedDecorating) {
            this.decorating = true;
        }
        FastDecoContext.enter();
        try {
            original.call(biomeIn, worldIn, random);
        } finally {
            FastDecoContext.exit();
            if (ownedDecorating) {
                this.decorating = false;
            }
        }
    }

    @WrapMethod(method = "generateOres")
    private void rtgc$wrapGenerateOres(World worldIn, Random random, Operation<Void> original) {
        FastOreContext.enter();
        try {
            original.call(worldIn, random);
        } finally {
            FastOreContext.exit();
        }
    }

    @Inject(method = "genStandardOre1", at = @At("HEAD"), cancellable = true)
    private void rtgc$skipStandardOre1(World worldIn, Random random, int blockCount,
                                       WorldGenerator generator,
                                       int minHeight, int maxHeight, CallbackInfo ci) {
        if (RTGConfig.skipVanillaOreGen() && rtgc$isVanillaOreGenerator(generator)) {
            ci.cancel();
        }
    }

    @Inject(method = "genStandardOre2", at = @At("HEAD"), cancellable = true)
    private void rtgc$skipStandardOre2(World worldIn, Random random, int blockCount,
                                       WorldGenerator generator,
                                       int centerHeight, int spread, CallbackInfo ci) {
        if (RTGConfig.skipVanillaOreGen() && rtgc$isVanillaOreGenerator(generator)) {
            ci.cancel();
        }
    }

    @Unique
    private static boolean rtgc$isVanillaOreGenerator(WorldGenerator generator) {
        if (!(generator instanceof WorldGenMinable)) {
            return false;
        }
        final Block block = ((WorldGenMinable) generator).oreBlock.getBlock();
        return block == Blocks.DIRT
                || block == Blocks.GRAVEL
                || block == Blocks.STONE
                || block == Blocks.COAL_ORE
                || block == Blocks.IRON_ORE
                || block == Blocks.GOLD_ORE
                || block == Blocks.REDSTONE_ORE
                || block == Blocks.DIAMOND_ORE
                || block == Blocks.LAPIS_ORE
                || block == Blocks.QUARTZ_ORE
                || block == Blocks.EMERALD_ORE;
    }
}
