package com.bluelotuscoding.eidolonunchained.kubejs;

import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.bluelotuscoding.eidolonunchained.seer.Prophecy;
import com.bluelotuscoding.eidolonunchained.seer.Seers;
import dev.latvian.mods.kubejs.server.ServerEventJS;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** {@code EidolonUnchainedEvents.seer(e => …)}: the Seer's prophecies and trades, at server start and after every /reload (Wave D). */
public class SeerEventJS extends ServerEventJS {
    public SeerEventJS(MinecraftServer server) {
        super(server);
    }

    @Info("A prophecy: .offer .clue .message .research .objective(EidolonUnchained.tasks…) .offeredIf .near .weight .cooldown .onComplete .then .once/.repeatable")
    public Prophecy prophecy(String id) {
        return Seers.prophecy(Ids.of(id, "prophecy"));
    }

    @Info("A trade he offers (sneak + right-click always opens them): cost, result, how many times before it is used up")
    public void trade(ItemStack cost, ItemStack result, int uses) {
        Seers.trade(cost, ItemStack.EMPTY, result, uses);
    }

    @Info("A trade with two costs")
    public void trade(ItemStack cost, ItemStack cost2, ItemStack result, int uses) {
        Seers.trade(cost, cost2, result, uses);
    }
}
