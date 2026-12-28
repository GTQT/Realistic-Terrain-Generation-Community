package rtg.mixins.core;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import rtg.api.util.ChunkPopulationQueue;

@Mixin(Chunk.class)
public abstract class ChunkPopulationMixin {

    @WrapMethod(method = "populate(Lnet/minecraft/world/chunk/IChunkProvider;Lnet/minecraft/world/gen/IChunkGenerator;)V")
    private void rtgc$queuePopulation(IChunkProvider provider, IChunkGenerator generator, Operation<Void> original) {
        Chunk self = (Chunk) (Object) this;
        ChunkPopulationQueue.submit(self, provider, generator, () -> original.call(provider, generator));
    }
}
