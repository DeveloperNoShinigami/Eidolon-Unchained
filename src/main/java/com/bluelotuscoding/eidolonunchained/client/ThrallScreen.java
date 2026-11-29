package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.imbue.ImbueNbt;
import com.bluelotuscoding.eidolonunchained.network.EUNetwork;
import com.bluelotuscoding.eidolonunchained.network.ThrallRenamePacket;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.bluelotuscoding.eidolonunchained.thrall.ThrallMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;

/**
 * The thrall screen, laid out like the player's inventory: equipment slots down the left (humanoid thralls), the thrall
 * in the middle, its hands and 9-slot bag beside it, the owner's inventory below, a rename field on top and a stats panel
 * on the right. Drawn with plain fills (no texture). Unverified in a real client: the GameTests cover the menu, not this.
 */
public final class ThrallScreen extends AbstractContainerScreen<ThrallMenu> {
    private static final int PANEL_X = 180, PANEL_W = 120;
    private EditBox nameBox;
    private int textY;

    public ThrallScreen(ThrallMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 304;
        imageHeight = 184;
    }

    private LivingEntity thrall() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getEntity(menu.info.entityId()) instanceof LivingEntity living ? living : null;
    }

    @Override
    protected void init() {
        super.init();
        nameBox = new EditBox(font, leftPos + 8, topPos + 5, 150, 13, Component.translatable("eidolonunchained.thrall.name"));
        nameBox.setMaxLength(50);
        var thrall = thrall();
        nameBox.setValue(thrall != null && thrall.hasCustomName() ? thrall.getCustomName().getString() : "");
        nameBox.setHint(Component.translatable("eidolonunchained.thrall.name_hint"));
        // set after the value: opening must not send back a flattened copy of a styled name
        nameBox.setResponder(name -> EUNetwork.sendToServer(new ThrallRenamePacket(name)));
        addWidget(nameBox);
        setInitialFocus(nameBox);
    }

    @Override
    public void resize(Minecraft mc, int w, int h) {
        var name = nameBox.getValue();
        init(mc, w, h);
        if (!name.equals(nameBox.getValue())) nameBox.setValue(name);   // only an unsent edit is sent again
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == 256) {   // escape
            minecraft.player.closeContainer();
            return true;
        }
        // typing in the rename field must not close the screen (the inventory key)
        return nameBox.keyPressed(key, scan, modifiers) || nameBox.canConsumeInput() || super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partial) {
        renderBackground(gfx);
        super.render(gfx, mouseX, mouseY, partial);
        nameBox.render(gfx, mouseX, mouseY, partial);
        renderTooltip(gfx, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics gfx, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        window(gfx, x, y, imageWidth, imageHeight);
        for (var slot : menu.slots) inset(gfx, x + slot.x - 1, y + slot.y - 1, 18, 18, 0xFF8B8B8B);
        // the thrall, looking at the cursor
        inset(gfx, x + 27, y + 21, 52, 72, 0xFF000000);
        var thrall = thrall();
        if (thrall != null) {
            int scale = Math.max(3, Math.min(30, (int) (60 / Math.max(thrall.getBbHeight(), thrall.getBbWidth() * 1.5F))));
            // a named mob under the crosshair shows its nameplate, which would spill over the frame: not the crosshair's while drawn
            var dispatcher = minecraft.getEntityRenderDispatcher();   // MobRenderer reads the dispatcher's pick, not Minecraft's
            var picked = dispatcher.crosshairPickEntity;
            dispatcher.crosshairPickEntity = null;
            InventoryScreen.renderEntityInInventoryFollowsMouse(gfx, x + 53, y + 88, scale, x + 53 - mouseX, y + 50 - mouseY, thrall);
            dispatcher.crosshairPickEntity = picked;
        }
        // stats panel
        inset(gfx, x + PANEL_X, y + 6, PANEL_W, imageHeight - 12, 0xFF2B2B2B);
        textY = y + 12;
        stats(gfx, x + PANEL_X + 5);
    }

    /** A vanilla container window: black outline with stepped corners, white top-left bevel, grey bottom-right shadow. */
    private static void window(GuiGraphics gfx, int x, int y, int w, int h) {
        int r = x + w, b = y + h;
        gfx.fill(x + 2, y, r - 2, y + 1, 0xFF000000);            // outline, corners cut
        gfx.fill(x + 2, b - 1, r - 2, b, 0xFF000000);
        gfx.fill(x, y + 2, x + 1, b - 2, 0xFF000000);
        gfx.fill(r - 1, y + 2, r, b - 2, 0xFF000000);
        gfx.fill(x + 1, y + 1, x + 2, y + 2, 0xFF000000);
        gfx.fill(r - 2, y + 1, r - 1, y + 2, 0xFF000000);
        gfx.fill(x + 1, b - 2, x + 2, b - 1, 0xFF000000);
        gfx.fill(r - 2, b - 2, r - 1, b - 1, 0xFF000000);
        gfx.fill(x + 2, y + 1, r - 2, b - 1, 0xFFC6C6C6);        // body
        gfx.fill(x + 1, y + 2, r - 1, b - 2, 0xFFC6C6C6);
        gfx.fill(x + 2, y + 1, r - 3, y + 3, 0xFFFFFFFF);        // light from the top left
        gfx.fill(x + 1, y + 2, x + 3, b - 3, 0xFFFFFFFF);
        gfx.fill(x + 3, y + 3, x + 4, y + 4, 0xFFFFFFFF);
        gfx.fill(x + 3, b - 3, r - 2, b - 1, 0xFF555555);        // shadow bottom right
        gfx.fill(r - 3, y + 3, r - 1, b - 2, 0xFF555555);
        gfx.fill(r - 4, b - 4, r - 3, b - 3, 0xFF555555);
    }

    /** A sunken box as vanilla draws slots: dark top and left edge, white bottom and right edge. */
    private static void inset(GuiGraphics gfx, int x, int y, int w, int h, int fill) {
        gfx.fill(x, y, x + w, y + h, 0xFFFFFFFF);
        gfx.fill(x, y, x + w - 1, y + h - 1, 0xFF373737);
        gfx.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private void stats(GuiGraphics gfx, int x) {
        line(gfx, x, Component.translatable("eidolonunchained.thrall.health", format(menu.health()), format(menu.maxHealth())), 0xFFFF6B6B);
        line(gfx, x, Component.translatable("eidolonunchained.thrall.armour", menu.armour()), 0xFFB0C4DE);
        if (menu.attack() >= 0) line(gfx, x, Component.translatable("eidolonunchained.thrall.attack", format(menu.attack())), 0xFFFFC46B);
        line(gfx, x, Component.translatable("eidolonunchained.thrall.speed", String.format("%.2f", menu.speed())), 0xFFA0E0A0);
        textY += 4;
        var patron = menu.info.patron();
        line(gfx, x, Component.translatable("eidolonunchained.thrall.serves", patron == null ? Component.translatable("eidolonunchained.thrall.none") : Patrons.deityName(patron)), 0xFFE0C0FF);
        if (patron != null) line(gfx, x + 4, Component.translatable("eidolonunchained.thrall.reputation", format(menu.reputation())), 0xFFC8A8E8);
        line(gfx, x, Component.translatable("eidolonunchained.thrall.owner", menu.info.owner()), 0xFFFFFFFF);
        if (!menu.info.chants().isEmpty()) {
            textY += 4;
            line(gfx, x, Component.translatable("eidolonunchained.thrall.chants"), 0xFF9FD3FF);
            for (int i = 0; i < menu.info.chants().size() && i < 5; i++) line(gfx, x + 4, ImbueNbt.chantName(menu.info.chants().get(i)), 0xFFD0D0D0);
            if (menu.info.chants().size() > 5) line(gfx, x + 4, Component.literal("..."), 0xFFD0D0D0);
        }
        if (menu.energy() >= 0) {
            textY += 4;
            line(gfx, x, Component.translatable("eidolonunchained.thrall.energy", menu.energy(), menu.maxEnergy()), 0xFF7FFFD4);
            line(gfx, x, Component.translatable(menu.awake() ? "eidolonunchained.thrall.awake" : "eidolonunchained.thrall.dormant"), menu.awake() ? 0xFFFFE066 : 0xFF909090);
        }
    }

    /** One stats line, wrapped to the panel. */
    private void line(GuiGraphics gfx, int x, Component text, int color) {
        for (var row : font.split(text, PANEL_W - (x - leftPos - PANEL_X) - 5)) {   // the same 5 px margin on the right as on the left
            gfx.drawString(font, row, x, textY, color, false);
            textY += 10;
        }
    }

    private static String format(float v) {
        return v == (int) v ? Integer.toString((int) v) : String.format("%.1f", v);
    }

    @Override
    protected void renderLabels(GuiGraphics gfx, int mouseX, int mouseY) {
        gfx.drawString(font, playerInventoryTitle, 8, 93, 0xFF404040, false);
    }
}
