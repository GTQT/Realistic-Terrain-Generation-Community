package rtg.api.util;

import org.junit.jupiter.api.Test;
import rtg.api.util.ChunkPopulationQueue.PendingKey;
import rtg.api.util.ChunkPopulationQueue.Scheduler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DecorationContextTest {

    @Test
    void fastDecoContextBalancesNestedFramesAndUnderflow() {
        assertFalse(FastDecoContext.isActive());
        FastDecoContext.enter();
        assertTrue(FastDecoContext.isActive());
        FastDecoContext.enter();
        assertTrue(FastDecoContext.isActive());
        FastDecoContext.exit();
        assertTrue(FastDecoContext.isActive());
        FastDecoContext.exit();
        assertFalse(FastDecoContext.isActive());
        FastDecoContext.exit();
        assertFalse(FastDecoContext.isActive());
    }

    @Test
    void fastOreContextBalancesNestedFramesWithoutClobberingOuterScope() {
        assertFalse(FastOreContext.isActive());
        FastOreContext.enter();
        assertTrue(FastOreContext.isActive());
        FastOreContext.enter();
        assertTrue(FastOreContext.isActive());
        FastOreContext.exit();
        assertTrue(FastOreContext.isActive());
        FastOreContext.exit();
        assertFalse(FastOreContext.isActive());
        FastOreContext.exit();
        assertFalse(FastOreContext.isActive());
    }

    @Test
    void queueRemainsActiveWithoutFastDecoAndDrainsOnOuterDecorationExit() {
        Scheduler scheduler = new Scheduler(8, dropped -> {});
        List<String> events = new ArrayList<>();
        Object chunk = new Object();
        assertFalse(FastDecoContext.isActive());

        scheduler.enterDecoration();
        scheduler.enterDecoration();
        scheduler.submit(new PendingKey(chunk, "p", "g"), () -> events.add("sync"), () -> events.add("deferred"));
        assertTrue(events.isEmpty());
        scheduler.exitDecoration();
        assertTrue(scheduler.isDecorating());
        assertTrue(events.isEmpty());
        scheduler.exitDecoration();

        assertFalse(scheduler.isDecorating());
        assertEquals(Collections.singletonList("deferred"), events);
    }
}
