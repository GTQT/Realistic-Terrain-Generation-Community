package rtg.api.world.gen.feature.tree.rtg;

import org.junit.jupiter.api.Test;
import rtg.api.world.gen.feature.tree.rtg.SaplingGenerationPolicy.Ground;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static rtg.api.world.gen.feature.tree.rtg.SaplingGenerationPolicy.allowsGround;
import static rtg.api.world.gen.feature.tree.rtg.SaplingGenerationPolicy.stateAfterGeneration;

class SaplingGenerationPolicyTest {
    @Test
    void unlistedSoilRequiresSaplingSupportEvenWhenSandIsAllowed() {
        BooleanSupplier supported = () -> true;
        BooleanSupplier unsupported = () -> false;

        for (boolean sandAllowed : new boolean[] {false, true}) {
            assertTrue(allowsGround(Ground.SOIL, false, sandAllowed, supported));
            assertFalse(allowsGround(Ground.SOIL, false, sandAllowed, unsupported));
            assertFalse(allowsGround(Ground.OTHER, false, sandAllowed, supported));
            assertFalse(allowsGround(Ground.OTHER, false, sandAllowed, unsupported));
            assertFalse(allowsGround(Ground.SAND, false, sandAllowed, supported));
            assertFalse(allowsGround(Ground.SAND, false, sandAllowed, unsupported));
        }
    }

    @Test
    void explicitGroundAndSandRulesTakePrecedenceOverPlantSupport() {
        BooleanSupplier unexpected = () -> fail("Only unlisted soil needs a plant support query");

        for (boolean sandAllowed : new boolean[] {false, true}) {
            assertTrue(allowsGround(Ground.SOIL, true, sandAllowed, unexpected), "vanilla soil");
            assertTrue(allowsGround(Ground.OTHER, true, sandAllowed, unexpected), "snow override");
            assertFalse(allowsGround(Ground.OTHER, false, sandAllowed, unexpected), "unlisted rock");
        }

        assertFalse(allowsGround(Ground.SAND, true, false, unexpected), "sand disabled");
        assertTrue(allowsGround(Ground.SAND, true, true, unexpected), "listed red sand or palm override");
        assertFalse(allowsGround(Ground.SAND, false, true, unexpected), "unlisted sand");
        assertFalse(allowsGround(Ground.SAND, false, false, unexpected));
    }

    @Test
    void failureRestoresTheOriginalStateAndSuccessOnlyClearsSaplings() {
        Predicate<String> sapling = state -> state.startsWith("sapling");
        String original = "sapling:oak:1";
        String other = "sapling:birch:0";
        String air = "air";

        for (String current : new String[] {original, other, "log", "leaves", air}) {
            assertEquals(original, stateAfterGeneration(false, original, current, sapling, air));
        }
        assertEquals(air, stateAfterGeneration(true, original, original, sapling, air));
        assertEquals("log", stateAfterGeneration(true, original, "log", sapling, air));
        assertEquals("leaves", stateAfterGeneration(true, original, "leaves", sapling, air));
    }
}
