package rtg.api.util;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

public final class FastOreContext {

    private static final ThreadLocal<Integer> DEPTH = new ThreadLocal<>();
    private static final boolean ENABLED =
            !"false".equalsIgnoreCase(System.getProperty("rtg.fastOre", "true"));

    private static int cachedChunkX = Integer.MIN_VALUE;
    private static int cachedChunkZ = Integer.MIN_VALUE;
    private static Chunk cachedChunk;
    private static int maskMismatchLogs;

    private FastOreContext() {
    }

    public static void enter() {
        DEPTH.set(depth() + 1);
        invalidateChunkCache();
    }

    public static void exit() {
        int next = depth() - 1;
        if (next <= 0) {
            DEPTH.remove();
        } else {
            DEPTH.set(next);
        }
        invalidateChunkCache();
    }

    public static boolean isActive() {
        return ENABLED && depth() > 0;
    }

    private static int depth() {
        Integer current = DEPTH.get();
        return current == null ? 0 : current;
    }

    private static void invalidateChunkCache() {
        cachedChunkX = Integer.MIN_VALUE;
        cachedChunkZ = Integer.MIN_VALUE;
        cachedChunk = null;
    }

    public static Chunk getLoadedChunk(World world, BlockPos pos) {
        return getLoadedChunkAt(world, pos.getX(), pos.getZ());
    }

    public static Chunk getLoadedChunkAt(World world, int x, int z) {
        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        if (chunkX == cachedChunkX && chunkZ == cachedChunkZ) {
            return cachedChunk;
        }
        Chunk chunk = world.getChunkProvider().getLoadedChunk(chunkX, chunkZ);
        cachedChunkX = chunkX;
        cachedChunkZ = chunkZ;
        cachedChunk = chunk;
        return chunk;
    }

    public static void noteMaskMismatch(String detail) {
        if (maskMismatchLogs++ < 5) {
            org.apache.logging.log4j.LogManager.getLogger("RTG").warn("[RTG] FastOreGen 位图不一致: " + detail);
        }
    }

    public static boolean setOreBlock(World world, BlockPos pos, IBlockState state, int flags) {
        Chunk chunk = getLoadedChunk(world, pos);
        if (chunk == null) {
            return world.setBlockState(pos, state, flags);
        }
        return chunk.setBlockState(pos, state) != null;
    }
}
