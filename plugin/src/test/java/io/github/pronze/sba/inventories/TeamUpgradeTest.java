package io.github.pronze.sba.inventories;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class TeamUpgradeTest {
    @Test
    public void nextTierPricesAndCapsAreConsistent() {
        var prices = List.of(4, 8, 12, 16);
        Map.of("protection", 4, "efficiency", 2, "sharpness", 1, "knockback", 1).forEach((key, limit) -> {
            for (int current = 0; current < limit; current++) {
                var offer = TeamUpgrade.next(key, current, limit, prices);
                assertTrue(offer.available());
                assertEquals(4 * (current + 1), offer.price());
                assertEquals(current + 1, offer.level());
            }
            assertFalse(TeamUpgrade.next(key, limit, limit, prices).available());
            assertFalse(TeamUpgrade.next(key, 1, 4, List.of(4)).available());
        });
    }
}
