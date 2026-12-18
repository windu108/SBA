package io.github.pronze.sba.inventories;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class TeamUpgradeTest {
    @Test
    public void progressMarksOwnedNextAndFutureLevels() {
        var prices = List.of(4, 8, 12, 16);
        var next = TeamUpgrade.next("protection", 1, 4, prices);
        assertEquals("§aI §8› §b§lII §8› §8III §8› §8IV", TeamShopMenu.progression(next));
        var max = TeamUpgrade.next("sharpness", 2, 2, prices);
        assertEquals("§aI §8› §aII", TeamShopMenu.progression(max));
    }

    @Test
    public void nextTierPricesAndCapsAreConsistent() {
        var prices = List.of(4, 8, 12, 16);
        Map.of("protection", 4, "efficiency", 2, "sharpness", 2, "knockback", 1).forEach((key, limit) -> {
            for (int current = 0; current < limit; current++) {
                var offer = TeamUpgrade.next(key, current, limit, prices);
                assertTrue(offer.available());
                assertEquals(4 * (current + 1), offer.price());
                assertEquals(current + 1, offer.level());
            }
            var maxed = TeamUpgrade.next(key, limit, limit, prices);
            assertFalse(maxed.available());
            assertEquals(limit.intValue(), maxed.level());
            assertEquals(0, maxed.price());
            assertFalse(TeamUpgrade.next(key, 1, 4, List.of(4)).available());
        });
    }
}
