package rtg.api.util;

import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;

import java.util.ArrayDeque;
import java.util.function.IntConsumer;

public final class ChunkPopulationQueue {

    static final int MAX_DRAIN = 8192;

    private static final ThreadLocal<Scheduler> SCHEDULER = ThreadLocal.withInitial(new java.util.function.Supplier<Scheduler>() {
        @Override
        public Scheduler get() {
            return new Scheduler(MAX_DRAIN, new IntConsumer() {
                @Override
                public void accept(int dropped) {
                    Logger.warn("RTG population queue exceeded {} chunks; dropping {} pending chunks",
                            MAX_DRAIN, dropped);
                }
            });
        }
    });

    private ChunkPopulationQueue() {
    }

    public static void enterDecoration() {
        SCHEDULER.get().enterDecoration();
    }

    public static void exitDecoration() {
        SCHEDULER.get().exitDecoration();
    }

    public static void submit(final Chunk chunk, final IChunkProvider provider,
                              final IChunkGenerator generator, final Runnable immediateAction) {
        if (chunk == null) {
            return;
        }
        SCHEDULER.get().submit(
                new PendingKey(chunk, provider, generator),
                immediateAction,
                new Runnable() {
                    @Override
                    public void run() {
                        chunk.populate(provider, generator);
                    }
                });
    }

    static final class PendingKey {
        private final Object chunk;
        private final Object provider;
        private final Object generator;

        PendingKey(Object chunk, Object provider, Object generator) {
            this.chunk = chunk;
            this.provider = provider;
            this.generator = generator;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof PendingKey)) return false;
            PendingKey that = (PendingKey) o;
            return chunk == that.chunk && provider == that.provider && generator == that.generator;
        }

        @Override
        public int hashCode() {
            int result = System.identityHashCode(chunk);
            result = 31 * result + System.identityHashCode(provider);
            result = 31 * result + System.identityHashCode(generator);
            return result;
        }
    }

    private static final class QueuedTask {
        private final Object key;
        private final Runnable replayAction;

        QueuedTask(Object key, Runnable replayAction) {
            this.key = key;
            this.replayAction = replayAction;
        }
    }

    static final class Scheduler {
        private final int maxDrain;
        private final IntConsumer onOverflow;
        private final ArrayDeque<QueuedTask> queue = new ArrayDeque<>();
        private boolean populating;
        private int decorationDepth;

        Scheduler(int maxDrain, IntConsumer onOverflow) {
            this.maxDrain = maxDrain;
            this.onOverflow = onOverflow;
        }

        void enterDecoration() {
            decorationDepth++;
        }

        void exitDecoration() {
            if (decorationDepth <= 0) {
                decorationDepth = 0;
                return;
            }
            decorationDepth--;
            if (decorationDepth == 0 && !populating && !queue.isEmpty()) {
                drainStandalone();
            }
        }

        boolean isDecorating() {
            return decorationDepth > 0;
        }

        int pendingCount() {
            return queue.size();
        }

        void submit(Object key, Runnable immediateAction, Runnable deferredAction) {
            if (decorationDepth > 0) {
                enqueue(key, deferredAction);
                return;
            }
            if (populating) {
                immediateAction.run();
                return;
            }
            populating = true;
            try {
                immediateAction.run();
                drainLoop();
            } finally {
                queue.clear();
                decorationDepth = 0;
                populating = false;
            }
        }

        private void enqueue(Object key, Runnable replayAction) {
            for (QueuedTask existing : queue) {
                if (existing.key.equals(key)) {
                    return;
                }
            }
            queue.add(new QueuedTask(key, replayAction));
        }

        private void drainStandalone() {
            populating = true;
            try {
                drainLoop();
            } finally {
                queue.clear();
                decorationDepth = 0;
                populating = false;
            }
        }

        private void drainLoop() {
            int processed = 0;
            while (!queue.isEmpty() && processed < maxDrain) {
                QueuedTask next = queue.poll();
                processed++;
                next.replayAction.run();
            }
            if (!queue.isEmpty()) {
                onOverflow.accept(queue.size());
                queue.clear();
            }
        }
    }
}
