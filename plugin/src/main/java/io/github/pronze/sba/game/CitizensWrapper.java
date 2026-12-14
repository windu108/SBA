package io.github.pronze.sba.game;

import java.util.HashMap;
import java.util.Map;

import org.screamingsandals.bedwars.api.game.GameStore;

import lombok.Getter;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.MemoryNPCDataStore;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.npc.NPCRegistry;

@Getter
class CitizensWrapper {
    private final NPCRegistry citizenRegistry = CitizensAPI.createAnonymousNPCRegistry(new MemoryNPCDataStore());
    private final Map<GameStore, NPC> citizensStores = new HashMap<>();

    public void destroy() {
        citizensStores.values().forEach(NPC::destroy);
        citizensStores.clear();
        citizenRegistry.deregisterAll();
    }
}
