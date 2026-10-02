package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.api.codex.CodexDecls;
import elucent.eidolon.api.spells.Sign;
import elucent.eidolon.capability.IReputation;
import elucent.eidolon.codex.Chapter;
import elucent.eidolon.codex.IndexPage;
import elucent.eidolon.util.KnowledgeUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.List;

/**
 * A codex index entry shown as a blank locked slot until the player meets every requirement the chapter declares ({@code .requiresFact},
 * {@code .requiresResearch}, {@code .requiresSign}, {@code .requiresDiscovery}, {@code .requiresReputation}). Eidolon's own
 * locked entries check one kind each; this checks them all, the same way they do (knowledge on the client player;
 * reputation from the integrated server, as Eidolon's {@code ReputationLockedEntry}; discoveries from the synced set).
 */
final class LockedIndexEntry extends IndexPage.IndexEntry {
    private final List<ResourceLocation> facts, research, discoveries;
    private final List<Sign> signs;
    private final List<CodexDecls.ReputationRequirement> reputation;

    LockedIndexEntry(Chapter chapter, ItemStack icon, List<ResourceLocation> facts, List<ResourceLocation> research, List<Sign> signs,
                     List<ResourceLocation> discoveries, List<CodexDecls.ReputationRequirement> reputation) {
        super(chapter, icon, true);   // always render: a locked chapter shows Eidolon's blank locked slot
        this.facts = List.copyOf(facts);
        this.research = List.copyOf(research);
        this.signs = List.copyOf(signs);
        this.discoveries = List.copyOf(discoveries);
        this.reputation = List.copyOf(reputation);
    }

    @Override
    public boolean isUnlocked() {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        for (var f : facts) if (!KnowledgeUtil.knowsFact(player, f)) return false;
        for (var r : research) if (!KnowledgeUtil.knowsResearch(player, r)) return false;
        for (var s : signs) if (!KnowledgeUtil.knowsSign(player, s)) return false;
        for (var d : discoveries) if (!DiscoveryClient.has(d)) return false;
        if (!reputation.isEmpty()) {
            var server = ServerLifecycleHooks.getCurrentServer();
            if (server == null) return false;
            var rep = server.overworld().getCapability(IReputation.INSTANCE).resolve().orElse(null);
            if (rep == null) return false;
            for (var r : reputation) if (rep.getReputation(player.getUUID(), r.deity()) < r.reputation()) return false;
        }
        return true;
    }
}
