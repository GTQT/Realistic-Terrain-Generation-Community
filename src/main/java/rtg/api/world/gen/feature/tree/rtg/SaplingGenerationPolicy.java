package rtg.api.world.gen.feature.tree.rtg;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

final class SaplingGenerationPolicy {
    enum Ground { SOIL, SAND, OTHER }

    private SaplingGenerationPolicy() {}

    static boolean allowsGround(Ground ground, boolean listed, boolean sandAllowed, BooleanSupplier sustainsSapling) {
        if (ground == Ground.SAND) {
            return sandAllowed && listed;
        }
        return listed || (ground == Ground.SOIL && sustainsSapling.getAsBoolean());
    }

    static <S> S stateAfterGeneration(boolean generated, S original, S current, Predicate<S> isSapling, S air) {
        if (!generated) {
            return original;
        }
        return isSapling.test(current) ? air : current;
    }
}
