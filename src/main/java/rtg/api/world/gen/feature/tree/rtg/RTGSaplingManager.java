package rtg.api.world.gen.feature.tree.rtg;

import net.minecraft.block.BlockSapling;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.terraingen.SaplingGrowTreeEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import rtg.api.util.Direction;
import rtg.api.util.FastDecoContext;
import rtg.api.world.deco.DecoTree;
import rtg.api.world.deco.DecoVariableAcacia;
import rtg.api.world.deco.DecoVariableBirch;
import rtg.api.world.deco.DecoVariableDarkOak;
import rtg.api.world.deco.DecoVariableOak;
import rtg.api.world.deco.DecoVariableSpruce;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

public class RTGSaplingManager {
	
	/* algorithm: REGISTRY has the actions to be performed on a growing sapling 
	 * SAPLINGS stores the tree materials
	 * a sapling block can be in SAPLINGS but not REGISTRY, meaning RTG can use that sapling's
	 * material in an RTG tree, but cannot make an RTG tree of that sapling
	 * Something should not be in REGISTRY but not SAPLINGS hence private;
	 */
	private static HashMap<IBlockState,RTGSaplingAction> REGISTRY = vanillaActions();
	
	private static HashMap<IBlockState, TreeMaterials> SAPLINGS = vanillaMaterials();
	
	public static void register(IBlockState sapling, TreeMaterials materials, RTGSaplingAction action) {
		REGISTRY.put(sapling, action);
		SAPLINGS.put(sapling, materials);
	}
	
	public static void setSapling(IBlockState sapling, TreeMaterials materials)  {
		if (materials == null) throw new RuntimeException();
		if (sapling == null) throw new RuntimeException();
		
		SAPLINGS.put(sapling, materials);
	}
	
	public static boolean isSapling(IBlockState possible) {
		IBlockState possibleUngrown = possible;
		if (possible.getPropertyKeys().contains(BlockSapling.STAGE)) {
		    possibleUngrown = possible.withProperty(BlockSapling.STAGE, Integer.valueOf(0));
		}
		return SAPLINGS.containsKey(possibleUngrown);
	}
	
	public static boolean manages(IBlockState possible) {
		IBlockState possibleUngrown = possible;
		if (possible.getPropertyKeys().contains(BlockSapling.STAGE)) {
		    possibleUngrown = possible.withProperty(BlockSapling.STAGE, Integer.valueOf(0));
		}
		return REGISTRY.containsKey(possibleUngrown);
	}
	
	public static TreeMaterials materialsFor(IBlockState sapling) {
		IBlockState saplingUngrown = sapling;
		if (sapling.getPropertyKeys().contains(BlockSapling.STAGE)) {
		    saplingUngrown = sapling.withProperty(BlockSapling.STAGE, Integer.valueOf(0));
		}
		return SAPLINGS.get(saplingUngrown);
	}
	
	public static RTGSaplingAction actionFor(IBlockState sapling) {
		IBlockState saplingUngrown = sapling;
		if (sapling.getPropertyKeys().contains(BlockSapling.STAGE)) {
		    saplingUngrown = sapling.withProperty(BlockSapling.STAGE, Integer.valueOf(0));
		}
		return REGISTRY.get(saplingUngrown);
	}
	

	private static HashMap<IBlockState, RTGSaplingAction> vanillaActions() {
		HashMap<IBlockState, RTGSaplingAction> result = new HashMap<>();
		result.put(Blocks.SAPLING.getDefaultState(),new OakSaplingAction());
		result.put(Blocks.SAPLING.getStateFromMeta(1),new SpruceSaplingAction());
		result.put(Blocks.SAPLING.getStateFromMeta(2),new RTGSaplingAction(new DecoVariableBirch()));
		result.put(Blocks.SAPLING.getStateFromMeta(4),new RTGSaplingAction(new DecoVariableAcacia()));
		result.put(Blocks.SAPLING.getStateFromMeta(5),new DarkOakSaplingAction());
		return result;
	}
	
	private static HashMap<IBlockState,TreeMaterials> vanillaMaterials() {
		HashMap<IBlockState, TreeMaterials> result = new HashMap<>();
		result.put(Blocks.SAPLING.getDefaultState(),TreeMaterials.Picker.oak);
		result.put(Blocks.SAPLING.getStateFromMeta(1),TreeMaterials.spruce);
		result.put(Blocks.SAPLING.getStateFromMeta(2),TreeMaterials.Picker.birch);
		result.put(Blocks.SAPLING.getStateFromMeta(3),TreeMaterials.jungle);
		result.put(Blocks.SAPLING.getStateFromMeta(4),TreeMaterials.Picker.acacia);
		result.put(Blocks.SAPLING.getStateFromMeta(5),TreeMaterials.Picker.darkOak);
		return result;
	}
	
	
    public static boolean manage(SaplingGrowTreeEvent event) {
        World world = event.getWorld();
        if (world.isRemote || FastDecoContext.isActive()) return false;
        return manage(event, world::getBlockState, (pos, state) -> world.setBlockState(pos, state, 2),
                (action, trunk, height) -> {
                    SaplingCounter counter = new SaplingCounter(world, trunk);
                    return generateCaptured(world, () -> action.generate(
                            world, event.getRand(), trunk, height, counter.log(), counter.leaves()));
                });
    }

    private static boolean generateCaptured(World world, BooleanSupplier generate) {
        ArrayList<BlockSnapshot> outer = world.capturedBlockSnapshots;
        boolean capturing = world.captureBlockSnapshots;
        boolean restoring = world.restoringBlockSnapshots;
        TreeSnapshots changes = new TreeSnapshots();
        try {
            world.capturedBlockSnapshots = changes;
            world.captureBlockSnapshots = true;
            // breakBlock can trigger drops even before Forge delivers the deferred notifications.
            world.restoringBlockSnapshots = true;
            if (!changes.attempt(generate)) return false;
        } finally {
            world.capturedBlockSnapshots = outer;
            world.captureBlockSnapshots = capturing;
            world.restoringBlockSnapshots = restoring;
        }

        // Bonemeal's outer Forge placement owns its notifications and possible cancellation.
        if (capturing) {
            outer.addAll(changes);
        } else {
            for (BlockSnapshot change : changes) {
                BlockPos pos = change.getPos();
                IBlockState state = world.getBlockState(pos);
                if (!state.getBlock().hasTileEntity(state)) {
                    state.getBlock().onBlockAdded(world, pos, state);
                }
                world.markAndNotifyBlock(pos, null, change.getReplacedBlock(), state, change.getFlag());
            }
        }
        return true;
    }

    static final class TreeSnapshots extends ArrayList<BlockSnapshot> {
        private BlockPos restoringPos;

        @Override
        public boolean add(BlockSnapshot change) {
            // During rollback, capture secondary writes such as leaf decay, but never the undo itself.
            if (change.getPos().equals(restoringPos)) return false;
            // Forge records before breakBlock, which could spill a container's contents.
            if (restoringPos == null && change.getNbt() != null) throw new TileEntityObstruction();
            return super.add(change);
        }

        @Override
        public boolean remove(Object change) {
            // Forge removes a failed write by value, which can erase an earlier identical snapshot.
            for (int i = size() - 1; i >= 0; i--) {
                if (get(i) == change) {
                    remove(i);
                    return true;
                }
            }
            return false;
        }

        boolean attempt(BooleanSupplier generate) {
            boolean success = false;
            try {
                success = generate.getAsBoolean();
                return success;
            } catch (TileEntityObstruction blocked) {
                return false;
            } finally {
                if (!success) {
                    while (!isEmpty()) {
                        BlockSnapshot change = remove(size() - 1);
                        restoringPos = change.getPos();
                        change.restore(true, false);
                    }
                    restoringPos = null;
                }
            }
        }

        private static final class TileEntityObstruction extends RuntimeException {}
    }

    @FunctionalInterface
    interface Generator {
        boolean generate(RTGSaplingAction action, BlockPos trunk, int height);
    }

    static boolean manage(SaplingGrowTreeEvent event, Function<BlockPos, IBlockState> read,
                          BiConsumer<BlockPos, IBlockState> write, Generator generator) {
        BlockPos pos = event.getPos().toImmutable();
        int groupSize = countSaplingGroup(read, pos);
        if (groupSize < 2) return false;

        BlockPos trunk = pos;
        if (!manages(read.apply(pos))) groupSize = 1;
        for (Direction direction : Direction.list()) {
            BlockPos candidate = direction.moved(pos);
            int count = countSaplingGroup(read, candidate);
            if (count > groupSize && manages(read.apply(candidate))) {
                groupSize = count;
                trunk = candidate;
            }
        }

        IBlockState center = read.apply(trunk);
        RTGSaplingAction action = actionFor(center);
        if (action == null) return false;

        // Some generators replace the lower trunk before failing a crown placement.
        Map<BlockPos, IBlockState> originals = new LinkedHashMap<>(groupSize);
        originals.put(trunk, center);
        for (Direction direction : Direction.list()) {
            BlockPos adjacent = direction.moved(trunk);
            IBlockState state = read.apply(adjacent);
            if (isSapling(state)) originals.put(adjacent, state);
        }

        int height = 6 + (groupSize - 2) * 5 + event.getRand().nextInt(5);
        boolean generated = generator.generate(action, trunk, height);
        if (generated) event.setResult(Event.Result.DENY);
        originals.forEach((location, original) -> {
            IBlockState current = read.apply(location);
            IBlockState target = SaplingGenerationPolicy.stateAfterGeneration(
                    generated, original, current, RTGSaplingManager::isSapling, Blocks.AIR.getDefaultState());
            if (current != target) write.accept(location, target);
        });
        return generated;
    }

	private static class OakSaplingAction extends RTGSaplingAction{
		// can also produce a Swamp Willow
		
		private DecoTree swampWillow = new DecoTree(new TreeRTGSalixMyrtilloides());

		public OakSaplingAction() {
			super(new DecoVariableOak());
		}
		
		//@SuppressWarnings("unused")  
		public boolean generate(World world, Random rand, BlockPos pos, int actualHeight, IBlockState log, IBlockState leaves) {
			if (obtuseAngle(world,pos)) {
				swampWillow.setLogBlock(log);
				swampWillow.setLeavesBlock(leaves);
				return swampWillow.doGenerate(world, rand, pos, actualHeight);
			}
			
			return super.generate(world, rand, pos, actualHeight, log, leaves);
			
		}
	}
	
	private static class SpruceSaplingAction extends RTGSaplingAction{
		// skips 2x2
		
		public SpruceSaplingAction() {
			super(new DecoVariableSpruce());
		}
		
		//@SuppressWarnings("unused")  
		public boolean generate(World world, Random rand, BlockPos pos, int actualHeight,  IBlockState log, IBlockState leaves) {
			if (is2x2(world,pos,Blocks.SAPLING.getStateFromMeta(1))) {
				return false;// hand back to vanilla
			}

			return super.generate(world, rand, pos, actualHeight, log, leaves);
		}
	}
	
	private static class DarkOakSaplingAction extends RTGSaplingAction{
		// skips 2x2
		
		public DarkOakSaplingAction() {
			super(new DecoVariableDarkOak());
		}
		
		public boolean generate(World world, Random rand, BlockPos pos, int actualHeight,  IBlockState log, IBlockState leaves) {
			if (is2x2(world,pos,Blocks.SAPLING.getStateFromMeta(5))) {
				return false;// hand back to vanilla
			}

			return super.generate(world, rand, pos, actualHeight, log, leaves);
		}
	}
	
    private static int countSaplingGroup(Function<BlockPos, IBlockState> read, BlockPos pos) {
        if (!isSapling(read.apply(pos))) return 0;
        int found = 1;
        for (Direction direction : Direction.list()) {
            if (isSapling(read.apply(direction.moved(pos)))) found++;
        }
        return found;
    }

     static boolean obtuseAngle(World world, BlockPos pos) {
    	ArrayList<Direction> found = new ArrayList<>();
    		
    	for (Direction direction: Direction.list()) {
    		if (isSapling(world.getBlockState(direction.moved(pos)))) {
    			found.add(direction);
    		}
    	}
    	if (found.size() == 2) {
    		//must be two
    		int different = found.get(1).index - found.get(0).index;
    		if (different==3) return true;// obtuse angle
    		if (different==5) return true;// obtuse the other way
    	}
    	return false;
    }
     
     private static boolean is2x2(World world, BlockPos pos,IBlockState saplingBlock) {
    	 
         if (countSaplingGroup(world::getBlockState, pos) != 4) return false;
     	
     	// northeast
     	if (world.getBlockState(pos.north()) == saplingBlock) 
     		if (world.getBlockState(pos.east()) == saplingBlock)
         		if (world.getBlockState(pos.east().north()) == saplingBlock) return true;

     	// northwest
     	if (world.getBlockState(pos.north()) == saplingBlock) 
     		if (world.getBlockState(pos.west()) == saplingBlock)
         		if (world.getBlockState(pos.west().north()) == saplingBlock) return true;
     	// southeast
     	if (world.getBlockState(pos.south()) == saplingBlock) 
     		if (world.getBlockState(pos.east()) == saplingBlock)
         		if (world.getBlockState(pos.east().south()) == saplingBlock) return true;

     	// southwest
     	if (world.getBlockState(pos.south()) == saplingBlock) 
     		if (world.getBlockState(pos.west()) == saplingBlock)
         		if (world.getBlockState(pos.west().south()) == saplingBlock) return true;
     	
     	// none of the above
     	return false;
     }
     
}
