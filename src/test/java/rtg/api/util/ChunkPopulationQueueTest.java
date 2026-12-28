package rtg.api.util;

import org.junit.jupiter.api.Test;
import rtg.api.util.ChunkPopulationQueue.PendingKey;
import rtg.api.util.ChunkPopulationQueue.Scheduler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkPopulationQueueTest {

    private static final class MockChunk {
        final int x;
        final int z;
        boolean populated;
        int populateCalls;

        MockChunk(int x, int z, boolean populated) {
            this.x = x;
            this.z = z;
            this.populated = populated;
        }
    }

    private static final class MiniWorld {
        final Map<Long, MockChunk> loaded = new HashMap<>();
        final Scheduler scheduler = new Scheduler(64, dropped -> {});
        final Object provider = new Object();
        final Object generator = new Object();

        static long key(int x, int z) {
            return (((long) x) << 32) | (z & 0xffffffffL);
        }

        MockChunk load(int x, int z, boolean alreadyPopulated) {
            MockChunk chunk = new MockChunk(x, z, alreadyPopulated);
            loaded.put(key(x, z), chunk);
            submitPublicPopulate(chunk);
            return chunk;
        }

        void submitPublicPopulate(MockChunk chunk) {
            Runnable publicPopulate = () -> runVanillaPublicPopulate(chunk);
            scheduler.submit(new PendingKey(chunk, provider, generator), publicPopulate, () -> submitPublicPopulate(chunk));
        }

        private void runVanillaPublicPopulate(MockChunk c) {
            MockChunk north = loaded.get(key(c.x, c.z - 1));
            MockChunk east = loaded.get(key(c.x + 1, c.z));
            MockChunk south = loaded.get(key(c.x, c.z + 1));
            MockChunk west = loaded.get(key(c.x - 1, c.z));
            if (east != null && south != null && loaded.containsKey(key(c.x + 1, c.z + 1))) {
                populateSingle(c);
            }
            if (west != null && south != null && loaded.containsKey(key(c.x - 1, c.z + 1))) {
                populateSingle(west);
            }
            if (north != null && east != null && loaded.containsKey(key(c.x + 1, c.z - 1))) {
                populateSingle(north);
            }
            if (north != null && west != null) {
                MockChunk nw = loaded.get(key(c.x - 1, c.z - 1));
                if (nw != null) {
                    populateSingle(nw);
                }
            }
        }

        private void populateSingle(MockChunk target) {
            if (target.populated) {
                return;
            }
            target.populated = true;
            target.populateCalls++;
        }
    }

    @Test
    void all192ArrivalOrdersAndNeighborPopulatedStatesPopulateOriginOnce() {
        int[][] coords = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};
        List<int[]> perms = permutations(4);
        assertEquals(24, perms.size());
        int totalCases = 0;

        for (int[] order : perms) {
            for (int mask = 0; mask < 8; mask++) {
                totalCases++;
                MiniWorld world = new MiniWorld();
                world.scheduler.enterDecoration();
                for (int idx : order) {
                    boolean prePop = idx != 0 && ((mask & (1 << (idx - 1))) != 0);
                    world.load(coords[idx][0], coords[idx][1], prePop);
                }
                assertFalse(world.loaded.get(MiniWorld.key(0, 0)).populated);
                world.scheduler.exitDecoration();

                MockChunk origin = world.loaded.get(MiniWorld.key(0, 0));
                assertTrue(origin.populated, "Origin stuck unpopulated for mask=" + mask);
                assertEquals(1, origin.populateCalls);
            }
        }
        assertEquals(192, totalCases);
    }

    @Test
    void missingSoutheastNeighborNeverForcesPopulationUntilArrival() {
        MiniWorld world = new MiniWorld();
        world.scheduler.enterDecoration();
        world.load(0, 0, false);
        world.load(1, 0, false);
        world.load(0, 1, false);
        world.scheduler.exitDecoration();

        MockChunk origin = world.loaded.get(MiniWorld.key(0, 0));
        assertFalse(origin.populated);
        assertEquals(0, origin.populateCalls);

        world.load(1, 1, true);
        assertTrue(origin.populated);
        assertEquals(1, origin.populateCalls);
    }

    @Test
    void nestedDecorationDefersUntilOuterCompletesAndPreservesProviderPairs() {
        Scheduler scheduler = new Scheduler(16, dropped -> {});
        List<String> events = new ArrayList<>();
        Object chunkA = new Object();
        Object chunkB = new Object();
        Object prov1 = new Object();
        Object prov2 = new Object();
        Object gen1 = new Object();
        Object gen2 = new Object();

        scheduler.submit(new PendingKey(chunkA, prov1, gen1), () -> {
            events.add("outer-start");
            scheduler.enterDecoration();
            try {
                Runnable replayB1 = () -> scheduler.submit(new PendingKey(chunkB, prov1, gen1), () -> events.add("B-w1"), () -> {});
                Runnable replayB2 = () -> scheduler.submit(new PendingKey(chunkB, prov2, gen2), () -> events.add("B-w2"), () -> {});
                scheduler.submit(new PendingKey(chunkB, prov1, gen1), () -> events.add("BAD-sync"), replayB1);
                scheduler.submit(new PendingKey(chunkB, prov1, gen1), () -> events.add("BAD-dup"), replayB1);
                scheduler.submit(new PendingKey(chunkB, prov2, gen2), () -> events.add("BAD-sync2"), replayB2);
                assertEquals(2, scheduler.pendingCount());
            } finally {
                scheduler.exitDecoration();
            }
            events.add("outer-end");
        }, () -> {});

        assertEquals(Arrays.asList("outer-start", "outer-end", "B-w1", "B-w2"), events);
        assertFalse(scheduler.isDecorating());
        assertEquals(0, scheduler.pendingCount());
    }

    @Test
    void exceptionInOuterPopulateResetsDepthQueueAndPopulatingState() {
        AtomicInteger overflows = new AtomicInteger();
        Scheduler scheduler = new Scheduler(4, overflows::addAndGet);
        Object chunkA = new Object();
        Object chunkB = new Object();

        assertThrows(IllegalStateException.class, () -> scheduler.submit(new PendingKey(chunkA, "p", "g"), () -> {
            scheduler.enterDecoration();
            scheduler.submit(new PendingKey(chunkB, "p", "g"), () -> {}, () -> {});
            throw new IllegalStateException("boom");
        }, () -> {}));

        assertFalse(scheduler.isDecorating());
        assertEquals(0, scheduler.pendingCount());
        List<String> after = new ArrayList<>();
        scheduler.submit(new PendingKey(chunkB, "p", "g"), () -> after.add("recovered"), () -> {});
        assertEquals(Collections.singletonList("recovered"), after);
        assertEquals(0, overflows.get());
    }

    private static List<int[]> permutations(int n) {
        List<int[]> out = new ArrayList<>();
        int[] base = new int[n];
        for (int i = 0; i < n; i++) base[i] = i;
        permute(base, 0, out);
        return out;
    }

    private static void permute(int[] arr, int start, List<int[]> out) {
        if (start == arr.length) {
            out.add(arr.clone());
            return;
        }
        for (int i = start; i < arr.length; i++) {
            int tmp = arr[start];
            arr[start] = arr[i];
            arr[i] = tmp;
            permute(arr, start + 1, out);
            arr[i] = arr[start];
            arr[start] = tmp;
        }
    }
}
