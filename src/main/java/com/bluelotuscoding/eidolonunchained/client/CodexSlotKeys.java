package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.mixin.CodexGuiAccessor;
import com.bluelotuscoding.eidolonunchained.mixin.SignEntryAccessor;
import com.bluelotuscoding.eidolonunchained.mixin.SignIndexPageAccessor;
import com.bluelotuscoding.eidolonunchained.mixin.SignPageAccessor;
import com.bluelotuscoding.eidolonunchained.network.ChantInputPacket;
import com.bluelotuscoding.eidolonunchained.network.EUNetwork;
import elucent.eidolon.api.spells.Sign;
import elucent.eidolon.codex.CodexGui;
import elucent.eidolon.codex.Page;
import elucent.eidolon.codex.SignIndexPage;
import elucent.eidolon.codex.SignPage;
import elucent.eidolon.registries.EidolonSounds;
import elucent.eidolon.util.KnowledgeUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * Putting signs on chant slots without a command: with the codex open, hover a known sign (a sign grid tile or a sign
 * page) and press a slot key; the sign goes on that slot. Page geometry is Eidolon's (CodexGui 312×208, pages at
 * +14/+170, +24; sign grid tiles 48×48 on a 56×52 grid from +8, +4; a sign page's sign around +64, +80).
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
public final class CodexSlotKeys {
    private CodexSlotKeys() {
    }

    @SubscribeEvent
    public static void onKey(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof CodexGui gui)) return;
        int slot = -1;
        for (int i = 0; i < ChantClient.SLOT_KEYS.length; i++)
            if (ChantClient.SLOT_KEYS[i].matches(event.getKeyCode(), event.getScanCode())) slot = i;
        if (slot < 0) return;
        var mc = Minecraft.getInstance();
        var win = mc.getWindow();
        int mx = (int) (mc.mouseHandler.xpos() * win.getGuiScaledWidth() / win.getScreenWidth());
        int my = (int) (mc.mouseHandler.ypos() * win.getGuiScaledHeight() / win.getScreenHeight());
        var sign = hovered(gui, mx, my);
        if (sign == null || mc.player == null || !KnowledgeUtil.knowsSign(mc.player, sign)) return;
        EUNetwork.sendToServer(ChantInputPacket.assign(slot, sign.getRegistryName().toString()));
        var id = sign.getRegistryName();
        mc.player.displayClientMessage(Component.translatable("eidolonunchained.codex.slot_set",
                Component.translatable(id.getNamespace() + ".sign." + id.getPath()), slot + 1, ChantClient.SLOT_KEYS[slot].getTranslatedKeyMessage()), true);
        mc.player.playNotifySound(EidolonSounds.SELECT_RUNE.get(), SoundSource.NEUTRAL, 0.5f, 1f);
        event.setCanceled(true);
    }

    /** The sign under the mouse on the open two-page spread, or null. */
    static @Nullable Sign hovered(CodexGui gui, int mx, int my) {
        var acc = (CodexGuiAccessor) gui;
        int left = (gui.width - 312) / 2, top = (gui.height - 208) / 2 + 24;
        for (int side = 0; side < 2; side++) {
            var s = at(acc.eu$chapter().get(acc.eu$page() + side), left + (side == 0 ? 14 : 170), top, mx, my);
            if (s != null) return s;
        }
        return null;
    }

    private static @Nullable Sign at(@Nullable Page page, int x, int y, int mx, int my) {
        if (page instanceof SignPage p) return mx >= x + 24 && mx <= x + 104 && my >= y + 40 && my <= y + 120 ? ((SignPageAccessor) p).eu$sign() : null;
        if (page instanceof SignIndexPage p) {
            var entries = ((SignIndexPageAccessor) p).eu$entries();
            for (int i = 0; i < entries.size(); i++) {
                int xx = x + 8 + (i % 2) * 56, yy = y + 4 + (i / 2) * 52;
                if (mx >= xx && mx <= xx + 48 && my >= yy && my <= yy + 48) return ((SignEntryAccessor) entries.get(i)).eu$sign();
            }
        }
        return null;
    }
}
