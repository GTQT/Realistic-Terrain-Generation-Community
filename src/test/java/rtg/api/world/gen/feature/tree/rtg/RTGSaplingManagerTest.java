package rtg.api.world.gen.feature.tree.rtg;

import net.minecraft.block.BlockSapling;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.terraingen.SaplingGrowTreeEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class RTGSaplingManagerTest {
    private final BlockPos origin = new BlockPos(8, 70, 8);
    private final SaplingGrowTreeEvent event = new SaplingGrowTreeEvent(null, new Random(76), origin);
    private final Map<BlockPos, IBlockState> blocks = new HashMap<>();
    private final IBlockState young = Blocks.SAPLING.getDefaultState();
    private final IBlockState mature = young.withProperty(BlockSapling.STAGE, 1);
    private final IBlockState log = Blocks.LOG.getDefaultState();
    private final IBlockState air = Blocks.AIR.getDefaultState();
    private final RTGSaplingManager.TreeSnapshots changes = new RTGSaplingManager.TreeSnapshots();
    private int restores;
    private int writes;

    @BeforeAll
    static void bootstrapMinecraft() {
        if (!Bootstrap.isRegistered()) Bootstrap.register();
    }

    private boolean grow(RTGSaplingManager.Generator generator) {
        return RTGSaplingManager.manage(event, pos -> blocks.getOrDefault(pos, air), (pos, state) -> {
            blocks.put(pos, state);
            writes++;
        }, (action, trunk, height) -> changes.attempt(() -> generator.generate(action, trunk, height)));
    }

    private void place(BlockPos pos, IBlockState state) {
        IBlockState before = blocks.getOrDefault(pos, air);
        changes.add(new BlockSnapshot(0, pos, before.getBlock().getRegistryName(), 0, 2, null) {
            @Override
            public boolean restore(boolean force, boolean notifyNeighbors) {
                assertTrue(force && !notifyNeighbors);
                assertFalse(changes.add(this), "Undo must not capture itself");
                restores++;
                blocks.put(getPos(), before);
                return true;
            }
        });
        blocks.put(pos, state);
    }

    @Test
    void failedCrownRestoresSaplingsTrunkAndBranchesBeforeFallback() {
        blocks.put(origin, mature);
        blocks.put(origin.east(), young);
        blocks.put(origin.up(), air);
        blocks.put(origin.up(2), Blocks.VINE.getDefaultState());
        blocks.put(origin.up(3), Blocks.LEAVES.getDefaultState());
        blocks.put(origin.up(3).west(), air);
        blocks.put(origin.up(4), Blocks.GLASS.getDefaultState());
        Map<BlockPos, IBlockState> original = new HashMap<>(blocks);
        event.setResult(Event.Result.ALLOW);
        boolean handled = grow((action, trunk, height) -> {
            assertEquals(origin, trunk);
            assertTrue(height >= 6 && height <= 10);
            place(trunk, log);
            place(trunk.east(), log);
            for (int y = 1; y <= 3; y++) place(trunk.up(y), log);
            place(trunk.up(3).west(), Blocks.LEAVES.getDefaultState());
            place(trunk.up(2), air);
            return blocks.get(trunk.up(4)) == air;
        });
        assertFalse(handled);
        assertEquals(Event.Result.ALLOW, event.getResult());
        assertEquals(7, restores);
        assertTrue(changes.isEmpty());
        assertEquals(original, blocks);
        assertEquals(0, writes);
    }

    @Test
    void failedSquareRestoresEverySpeciesAndStageIncludingTheDiagonal() {
        blocks.put(origin, mature);
        blocks.put(origin.east(), young);
        blocks.put(origin.south(), Blocks.SAPLING.getStateFromMeta(1));
        blocks.put(origin.south().east(), Blocks.SAPLING.getStateFromMeta(2).withProperty(BlockSapling.STAGE, 1));
        Map<BlockPos, IBlockState> original = new HashMap<>(blocks);
        boolean handled = grow((action, trunk, height) -> {
            blocks.put(origin, log);
            blocks.put(origin.east(), air);
            blocks.put(origin.south(), young);
            blocks.put(origin.south().east(), Blocks.LEAVES.getDefaultState());
            return false;
        });
        assertFalse(handled);
        assertEquals(Event.Result.DEFAULT, event.getResult());
        assertEquals(original, blocks);
        assertEquals(4, writes);
    }

    @Test
    void selectedTrunkDeterminesWhichSaplingsAreRestored() {
        blocks.put(origin, mature);
        blocks.put(origin.east(), young);
        blocks.put(origin.east(2), mature);
        Map<BlockPos, IBlockState> original = new HashMap<>(blocks);
        assertFalse(grow((action, trunk, height) -> {
            assertEquals(origin.east(), trunk);
            blocks.put(trunk, log);
            blocks.put(trunk.east(), air);
            return false;
        }));
        assertEquals(2, writes);
        assertEquals(original, blocks);
        assertEquals(Event.Result.DEFAULT, event.getResult());
    }

    @Test
    void successfulOffCenterTreeClearsOnlyRemainingGroupSaplings() {
        blocks.put(origin, mature);
        blocks.put(origin.east(), young);
        boolean handled = grow((action, trunk, height) -> {
            place(trunk.east(), log);
            blocks.put(trunk.north(), young);
            return true;
        });
        assertTrue(handled);
        assertEquals(Event.Result.DENY, event.getResult());
        assertSame(air, blocks.get(origin));
        assertSame(log, blocks.get(origin.east()));
        assertSame(young, blocks.get(origin.north()));
        assertEquals(1, writes);
    }

    @Test
    void earlyRejectionDoesNotRewriteIntactSaplings() {
        blocks.put(origin, mature);
        blocks.put(origin.east(), young);
        Map<BlockPos, IBlockState> original = new HashMap<>(blocks);
        boolean handled = grow((action, trunk, height) -> {
            assertSame(RTGSaplingManager.actionFor(young), action);
            assertEquals(original, blocks);
            return false;
        });
        assertFalse(handled);
        assertEquals(Event.Result.DEFAULT, event.getResult());
        assertEquals(0, writes);
        assertEquals(original, blocks);
    }

    @Test
    void loneSaplingIsLeftForVanilla() {
        blocks.put(origin, mature);
        blocks.put(origin.east(), log);
        blocks.put(origin.east(2), young);
        Map<BlockPos, IBlockState> original = new HashMap<>(blocks);
        boolean handled = grow((action, trunk, height) -> fail("Lone sapling reached RTG generation"));
        assertFalse(handled);
        assertEquals(Event.Result.DEFAULT, event.getResult());
        assertEquals(new Random(76).nextInt(), event.getRand().nextInt());
        assertEquals(0, writes);
        assertEquals(original, blocks);
    }

    @Test
    void oakGroundCheckRestrictsPlantSupportToSoilAndKeepsExplicitOverrides() {
        TreeRTG tree = new TreeRTGQuercusNigra();
        BooleanSupplier supported = () -> true;
        BooleanSupplier unsupported = () -> false;
        assertTrue(tree.isGroundValid(Blocks.DIRT.getDefaultState(), false, unsupported));
        assertTrue(tree.isGroundValid(Blocks.DIRT.getStateFromMeta(2), false, unsupported));
        assertTrue(tree.isGroundValid(Blocks.GRASS.getDefaultState(), false, unsupported));
        assertFalse(tree.isGroundValid(Blocks.STONE.getDefaultState(), true, supported));
        assertFalse(tree.isGroundValid(Blocks.WATER.getDefaultState(), true, supported));
        assertFalse(tree.isGroundValid(Blocks.SAND.getDefaultState(), true, supported));
        assertFalse(tree.isGroundValid(Blocks.SAND.getStateFromMeta(1), false, supported));
        assertTrue(tree.isGroundValid(Blocks.SAND.getStateFromMeta(1), true, unsupported));

        tree.getValidGroundBlocks().clear();
        tree.getValidGroundBlocks().add(Blocks.SNOW.getDefaultState());
        assertTrue(tree.isGroundValid(Blocks.SNOW.getDefaultState(), false, unsupported));
        assertTrue(tree.isGroundValid(Blocks.DIRT.getDefaultState(), false, supported));
        assertTrue(tree.isGroundValid(Blocks.GRASS.getDefaultState(), false, supported));
        assertFalse(tree.isGroundValid(Blocks.DIRT.getDefaultState(), true, unsupported));
    }
}
