package io.github.pronze.sba.game.tasks;

import io.github.pronze.sba.game.GameStorage;
import io.github.pronze.sba.game.IArena;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.junit.Test;
import org.screamingsandals.bedwars.api.Team;
import org.screamingsandals.bedwars.api.game.ItemSpawner;
import org.screamingsandals.bedwars.api.game.ItemSpawnerTypeHolder;
import org.screamingsandals.bedwars.api.game.LocalGame;
import org.screamingsandals.bedwars.api.player.BWPlayer;
import org.screamingsandals.bedwars.api.types.server.LocationHolder;

import java.io.InputStreamReader;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.Assert.*;

public class TeamEffectsTest {
    private static <T> T stub(Class<T> type, InvocationHandler calls) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (self, method, args) ->
                switch (method.getName()) {
                    case "equals" -> self == args[0];
                    case "hashCode" -> System.identityHashCode(self);
                    default -> calls.invoke(self, method, args);
                }));
    }

    private final World world = stub(World.class, (p, m, a) -> null);
    private final List<BWPlayer> connected = new ArrayList<>();
    private final Map<BWPlayer, Team> teams = new HashMap<>();
    private final Map<Player, List<PotionEffect>> effects = new HashMap<>();
    private final Team base = team(0);
    private final Team opponents = team(50);
    private final LocalGame game = stub(LocalGame.class, (p, m, a) -> switch (m.getName()) {
        case "getActiveTeams" -> List.of(base, opponents);
        case "getConnectedPlayers" -> connected;
        case "getTeamOfPlayer" -> teams.get(a[0]);
        default -> throw new AssertionError(m);
    });
    private final GameStorage storage = new GameStorage(game);
    private final IArena arena = stub(IArena.class, (p, m, a) -> m.getName().equals("getGame") ? game : storage);

    private LocationHolder at(double x) {
        return stub(LocationHolder.class, (p, m, a) -> new Location(world, x, 0, 0));
    }

    private Team team(double x) {
        return stub(Team.class, (p, m, a) -> switch (m.getName()) {
            case "getRandomSpawn" -> at(x);
            case "getTarget" -> null;
            case "getPlayers" -> connected.stream().filter(player -> teams.get(player) == p).toList();
            default -> throw new AssertionError(m);
        });
    }

    private Player add(Team team, boolean spectator, double x) {
        var received = new ArrayList<PotionEffect>();
        var player = stub(Player.class, (p, m, a) -> switch (m.getName()) {
            case "getLocation" -> new Location(world, x, 0, 0);
            case "addPotionEffect" -> received.add((PotionEffect) a[0]);
            default -> throw new AssertionError(m);
        });
        var profile = stub(BWPlayer.class, (p, m, a) -> m.getName().equals("as") ? player : spectator);
        connected.add(profile);
        teams.put(profile, team);
        effects.put(player, received);
        return player;
    }

    private ItemSpawner generator(Team owner, String name, double x) {
        var type = stub(ItemSpawnerTypeHolder.class, (p, m, a) -> name);
        double[] amount = {1.0};
        return stub(ItemSpawner.class, (p, m, a) -> switch (m.getName()) {
            case "getTeam" -> owner;
            case "getLocation" -> at(x);
            case "getItemSpawnerType" -> type;
            case "getAmountPerSpawn" -> amount[0];
            case "setAmountPerSpawn" -> amount[0] = (double) a[0];
            default -> InvocationHandler.invokeDefault(p, m, a);
        });
    }

    private List<Map<?, ?>> shop() {
        var stream = getClass().getResourceAsStream("/shops/upgradeShop.yml");
        assertNotNull(stream);
        var items = YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8))
                .getMapList("data");
        assertEquals(10, items.size());
        return items;
    }

    @Test
    public void allThreeForgeOffersUseBedWarsOutputAndDoNotUpgradeOpponents() {
        var iron = generator(base, "iron", 5);
        var gold = generator(null, "gold", 7);
        var distantGold = generator(null, "gold", 25);
        var diamond = generator(null, "diamond", 22);
        var other = generator(opponents, "iron", 1);
        var neutral = generator(null, "iron", 2);
        var spawners = List.of(iron, gold, distantGold, diamond, other, neutral);
        var shop = shop();
        for (int tier = 1; tier <= 3; tier++) {
            var entry = shop.get(2 + tier);
            assertEquals((tier * 4) + " of emerald", entry.get("price"));
            var data = (Map<?, ?>) entry.get("properties");
            assertEquals("forge", data.get("name"));
            var types = ((List<?>) data.get("type")).stream().map(Object::toString).toList();
            double add = ((Number) data.get("add-levels")).doubleValue();
            double max = ((Number) data.get("max-level")).doubleValue();
            assertTrue(storage.buyForge(base, spawners, types, add, max));
            assertFalse(storage.buyForge(base, spawners, types, add, max));
        }
        assertEquals(1.3, iron.getAmountPerSpawn(), 0.0001);
        assertEquals(1.6, gold.getAmountPerSpawn(), 0.0001);
        assertEquals(1.3, diamond.getAmountPerSpawn(), 0.0001);
        for (var untouched : List.of(other, neutral, distantGold)) {
            assertEquals(1.0, untouched.getAmountPerSpawn(), 0.0001);
        }
        assertFalse(storage.buyForge(opponents, List.of(iron), List.of("iron"), 0.1, 1));
        assertTrue(storage.buyForge(opponents, spawners, List.of("iron"), 0.1, 1));
        assertTrue(new GameStorage(game).buyForge(base, spawners, List.of("iron"), 0.1, 1));
    }

    @Test
    public void purchasedEnchantmentsAreIndependentPerTeamAndMatch() {
        storage.setEnchantLevel(base, "sharpness", 1);
        storage.setEnchantLevel(base, "knockback", 2);
        storage.setEnchantLevel(base, "efficiency", 2);
        storage.setEnchantLevel(base, "protection", 4);
        assertEquals(1, storage.getSharpnessLevel(base).orElseThrow().intValue());
        assertEquals(2, storage.getKnockbackLevel(base).orElseThrow().intValue());
        assertEquals(2, storage.getEfficiencyLevel(base).orElseThrow().intValue());
        assertEquals(4, storage.getProtectionLevel(base).orElseThrow().intValue());
        assertEquals(0, storage.getEnchantLevel(opponents, "protection").orElseThrow().intValue());
        assertEquals(0, new GameStorage(game).getEnchantLevel(base, "sharpness").orElseThrow().intValue());
    }

    @Test
    public void healPoolOnlyRegeneratesActiveTeammatesInsideRadius() {
        var member = add(base, false, 7);
        var outside = add(base, false, 8);
        var enemy = add(opponents, false, 3);
        var eliminated = add(base, true, 3);
        storage.setPurchasedPool(base, true);
        assertTrue(storage.arePoolEnabled(base));
        assertFalse(storage.arePoolEnabled(opponents));
        HealPoolTask.heal(base, storage.getTargetBlockLocation(base).orElseThrow(), 49);
        assertSame(PotionEffectType.REGENERATION, effects.get(member).get(0).getType());
        for (var untouched : List.of(outside, enemy, eliminated)) assertTrue(effects.get(untouched).isEmpty());
    }

    @Test
    public void blindnessAndMiningFatigueConsumeOneChargeOnTheFirstEligibleEnemy() {
        add(base, false, 1);
        add(opponents, true, 1);
        add(null, false, 1);
        add(opponents, false, 8);
        assertTrue(BaseDefense.intruder(arena, base, 49).isEmpty());
        var intruder = add(opponents, false, 7);
        var second = add(opponents, false, 6);
        storage.setPurchasedBlindTrap(base, true);
        storage.setPurchasedMinerTrap(base, true);
        var target = BaseDefense.intruder(arena, base, 49).orElseThrow();
        assertSame(intruder, target);
        TrapTask.activate(storage, base, target);
        assertFalse(storage.areBlindTrapEnabled(base));
        assertTrue(storage.areMinerTrapEnabled(base));
        MinerTrapTask.activate(storage, base, target);
        assertFalse(storage.areMinerTrapEnabled(base));
        assertTrue(effects.get(second).isEmpty());
        var received = effects.get(intruder);
        assertSame(PotionEffectType.BLINDNESS, received.get(0).getType());
        assertEquals(60, received.get(0).getDuration());
        assertSame(PotionEffectType.SLOW_DIGGING, received.get(1).getType());
        assertEquals(200, received.get(1).getDuration());
    }

    @Test
    public void counterOffensiveBuffsTheDefendersAndCanRearm() {
        var member = add(base, false, 15);
        var spectator = add(base, true, 2);
        var enemy = add(opponents, false, 3);
        var data = (Map<?, ?>) shop().get(9).get("properties");
        var trap = new CustomTrap();
        trap.setIdentifier(data.get("identifier").toString());
        trap.setTarget(data.get("target").toString());
        trap.setEffects(new ArrayList<>());
        for (var effect : (List<?>) data.get("effects")) {
            var params = (Map<?, ?>) effect;
            trap.effects.add(CustomTrap.effect(params.get("type").toString(),
                    (int) params.get("duration"), (int) params.get("level")));
        }
        var id = trap.getIdentifier();
        storage.setPurchasedTrap(base, true, id);
        assertTrue(storage.areTrapEnabled(base, id));
        assertFalse(storage.areTrapEnabled(opponents, id));
        CustomTrapTask.apply(trap, base, enemy);
        assertEquals(2, effects.get(member).size());
        assertSame(PotionEffectType.JUMP, effects.get(member).get(0).getType());
        assertSame(PotionEffectType.REGENERATION, effects.get(member).get(1).getType());
        assertTrue(effects.get(spectator).isEmpty());
        assertTrue(effects.get(enemy).isEmpty());
        storage.setPurchasedTrap(base, false, id);
        assertFalse(storage.enabledTraps(base).iterator().hasNext());
        storage.setPurchasedTrap(base, true, id);
        assertTrue(storage.areTrapEnabled(base, id));
    }
}
