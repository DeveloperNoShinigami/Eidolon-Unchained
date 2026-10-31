package com.bluelotuscoding.eidolonunchained.research;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import elucent.eidolon.common.item.CompletedResearchItem;
import elucent.eidolon.registries.Registry;
import elucent.eidolon.registries.Researches;
import elucent.eidolon.util.KnowledgeUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Research at runtime: counts discovery triggers toward the scripted task sets of the notes a player carries, and says
 * so when a completed research scroll is read again (Eidolon does nothing then).
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class ResearchEvents {
    private ResearchEvents() {
    }

    @SubscribeEvent
    public static void onUseScroll(PlayerInteractEvent.RightClickItem event) {
        var stack = event.getItemStack();
        if (event.getLevel().isClientSide || !(stack.getItem() instanceof CompletedResearchItem)) return;
        var tag = stack.getTag();
        if (tag == null || !tag.contains("research")) return;
        var id = ResourceLocation.tryParse(tag.getString("research"));
        var research = id == null ? null : Researches.find(id);
        if (research != null && KnowledgeUtil.knowsResearch(event.getEntity(), id))
            event.getEntity().displayClientMessage(Component.translatable("eidolonunchained.research.already_known",
                    Component.translatable("research." + id.getNamespace() + "." + id.getPath())), true);
    }

    /** Every EU event (WorldEvents.fire): count it for each scripted task set on notes the player carries. */
    public static void track(EventContext ctx) {
        if (!(ctx.getPlayer() instanceof ServerPlayer sp)) return;
        for (var stack : sp.getInventory().items) {
            if (!stack.is(Registry.RESEARCH_NOTES.get()) || stack.getTag() == null) continue;
            var id = ResourceLocation.tryParse(stack.getTag().getString("research"));
            if (id == null || !(Researches.find(id) instanceof ScriptedResearch r)) continue;
            var set = r.set(stack.getTag().getInt("stepsDone"));
            if (set != null) set.track(stack, ctx, sp);
        }
    }
}
