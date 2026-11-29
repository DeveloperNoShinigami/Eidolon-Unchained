package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.seer.SealedLetterItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.bluelotuscoding.eidolonunchained.seer.SealedLetterItem.BURN;
import static com.bluelotuscoding.eidolonunchained.seer.SealedLetterItem.FLASH;
import static com.bluelotuscoding.eidolonunchained.seer.SealedLetterItem.UNFOLD;

/**
 * The sealed letter in every view, and its open sequence, timed from the stack's {@code open_at}/{@code open_len} so every
 * client plays it alike: the open clip cracks the seal and unfolds the sheet while the page starts to glow
 * ({@code sealed_letter_glowmask.png}, additive); an unseen hand writes the prophecy ({@code letter} lines) on the page in
 * the letter's own pixel script (font {@code eidolonunchained:letter}), the newest letters bright as fresh ink; then the
 * words alone flash as the Seer's sign does when he foresees (on, a frame off, on and held; full-bright with a glow
 * round each letter), the paper staying as it was; then it burns (textures {@code sealed_letter_burn_0..7}: charred
 * edges, a burn line, the sheet cut away; only the embers glow, {@code sealed_letter_burn_N_glow}) while the server sends
 * embers and ash. Slots and item frames always show it sealed. Its owner holds it up in both hands in first person, like
 * a map, to read.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
public class SealedLetterRenderer extends GeoItemRenderer<SealedLetterItem> {
    private static final ResourceLocation GLOW = rl("textures/item/sealed_letter_glowmask.png");
    private static final ResourceLocation[] BURNT = new ResourceLocation[8], EMBERS = new ResourceLocation[8];
    static {
        for (int i = 0; i < BURNT.length; i++) {
            BURNT[i] = rl("textures/item/sealed_letter_burn_" + i + ".png");
            EMBERS[i] = rl("textures/item/sealed_letter_burn_" + i + "_glow.png");
        }
    }
    private static final Style SCRIPT = Style.EMPTY.withFont(rl("letter"));
    // The open sheet in model units: x -9..9 (+x is the reader's left), y 0.5..26.5, the page face at z 0 facing -z.
    private static final float PAGE_LEFT = 7.5F, PAGE_TOP = 25F, PAGE_BOTTOM = 1.5F, PX = 8F;   // PX: font pixels per unit
    private static final int WIDTH = 120, LINE = 13;                     // 15 units of line; 13 px line pitch (12 px glyphs)
    private static final int INK = 0x2A0E3A, FRESH = 0xF2DAFF;           // violet-black ink; a just-written letter glows
    private static final int LIT = 0xF4ECFF, HALO = 0xA77FD6;            // the words' flash, as the Seer's sign

    public SealedLetterRenderer() {
        super(new DefaultedItemGeoModel<>(rl("sealed_letter")));
        addRenderLayer(new Sequence(this));
    }

    private static ResourceLocation rl(String path) {
        return new ResourceLocation(EidolonUnchained.MOD_ID, path);
    }

    /**
     * Ticks into the open sequence, or -1 (not opening, or shown as an icon). A letter that is never finished here (a
     * stranger's hands, the ground, a chest) rests written: no flash, no burn.
     */
    public static float age(ItemStack stack, ItemDisplayContext view) {
        if (stack == null || view == ItemDisplayContext.GUI || view == ItemDisplayContext.FIXED || !SealedLetterItem.isOpening(stack)) return -1;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return -1;
        float a = SealedLetterItem.openAge(stack, mc.level.getGameTime(), mc.getFrameTime());
        int len = stack.getTag().getInt("open_len");
        return a > len ? len - FLASH - BURN - 0.001F : Math.max(0, a);
    }

    /** The burn stage 0..7, or -1 before the burn. */
    private static int burnStage(ItemStack stack, float a) {
        float burn = (a - (stack.getTag().getInt("open_len") - BURN)) / BURN;
        return burn < 0 ? -1 : Math.min(BURNT.length - 1, (int) (burn * BURNT.length));
    }

    /** The Seer's foresee sign_glow curve, from its first frame: on, one frame off, on and held (~1.29 s). A step, no fade. */
    static boolean wordsLit(float t) {
        return t >= 0 && (t < 5 / 3F || t >= 2.5F && t < 25.83F);
    }

    /**
     * In another player's hand the opened letter is turned to its reader: flipped over about the sheet's middle (y 13),
     * so the page faces the holder, head up, and onlookers see its back.
     */
    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext view, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        boolean turn = (view == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || view == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) && age(stack, view) >= 0;
        if (turn) {
            pose.pushPose();
            pose.translate(0.5F, 0.51F + 13 / 16F, 0.5F);
            pose.mulPose(Axis.XP.rotationDegrees(180));
            pose.translate(-0.5F, -0.51F - 13 / 16F, -0.5F);
        }
        super.renderByItem(stack, view, pose, buffers, light, overlay);
        if (turn) pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(SealedLetterItem item) {
        float a = age(currentItemStack, renderPerspective);
        int stage = a < 0 ? -1 : burnStage(currentItemStack, a);
        return stage < 0 ? super.getTextureLocation(item) : BURNT[stage];
    }

    /** Slots and item frames animate apart from the same stack in hand, so they stay sealed (like the codex book). */
    @Override
    public long getInstanceId(SealedLetterItem animatable) {
        long id = super.getInstanceId(animatable);
        return renderPerspective == ItemDisplayContext.GUI || renderPerspective == ItemDisplayContext.FIXED ? ~id : id;
    }

    /** The page's glow, the embers and the writing, over the animated model. */
    private static final class Sequence extends GeoRenderLayer<SealedLetterItem> {
        Sequence(SealedLetterRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, SealedLetterItem item, BakedGeoModel model, RenderType type, MultiBufferSource buffers, VertexConsumer buffer,
                           float partialTick, int light, int overlay) {
            var r = (SealedLetterRenderer) getRenderer();
            var stack = r.getCurrentItemStack();
            float a = age(stack, r.renderPerspective);
            if (a < 0) return;
            int len = stack.getTag().getInt("open_len"), written = len - FLASH - BURN, burns = len - BURN;
            int writing = Math.max(1, written - UNFOLD);
            // the page glows as it opens and brighter as the hand writes; it holds through the words' flash, out in the fire
            float glow = a < UNFOLD ? 0.35F * Mth.clamp((a - 16) / 14F, 0, 1) : a < written ? 0.35F + 0.25F * (a - UNFOLD) / writing : a < burns ? 0.6F : 0;
            if (glow > 0) glow(r, model, pose, buffers, item, GLOW, partialTick, overlay, glow);
            int stage = burnStage(stack, a);
            if (stage >= 0) glow(r, model, pose, buffers, item, EMBERS[stage], partialTick, overlay, 1);
            if (a >= UNFOLD) {
                float fade = a < burns ? 1 : 1 - Mth.clamp((a - burns) / (BURN * 0.375F), 0, 1);
                write(pose, stack, (a - UNFOLD) / writing, writing, a < burns && wordsLit(a - written), fade, buffers);
            }
        }

        private static void glow(SealedLetterRenderer r, BakedGeoModel model, PoseStack pose, MultiBufferSource buffers, SealedLetterItem item,
                                 ResourceLocation mask, float partialTick, int overlay, float strength) {
            var glowType = RenderType.eyes(mask);
            r.reRender(model, pose, buffers, item, glowType, buffers.getBuffer(glowType), partialTick, LightTexture.FULL_BRIGHT, overlay, strength, strength, strength, 1);
        }
    }

    // ---- the writing ----
    private record Layout(List<String> lines, float scale) {}
    private static final Map<String, Layout> LAYOUTS = new LinkedHashMap<>(8, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Layout> eldest) {
            return size() > 16;                                              // a few letters open at once nearby
        }
    };

    /** The letter's lines wrapped to the page; a prophecy too long for it is written smaller. */
    private static Layout layout(ItemStack stack, Font font) {
        var list = stack.getTag().getList("letter", Tag.TAG_STRING);
        return LAYOUTS.computeIfAbsent(list.toString(), key -> {
            var text = new ArrayList<String>();
            for (int i = 0; i < list.size(); i++) {
                Component line = Component.Serializer.fromJson(list.getString(i));
                if (line != null) text.add(line.getString());
            }
            float scale = 1;
            List<String> lines = wrap(text, font, WIDTH);
            float room = (PAGE_TOP - PAGE_BOTTOM) * PX;
            if (lines.size() * LINE > room) {
                scale = Mth.sqrt(room / (lines.size() * LINE));
                lines = wrap(text, font, (int) (WIDTH / scale));
                scale = Math.min(scale, room / (lines.size() * LINE));
            }
            return new Layout(lines, scale);
        });
    }

    private static List<String> wrap(List<String> text, Font font, int width) {
        var out = new ArrayList<String>();
        for (var t : text) for (var part : font.getSplitter().splitLines(t, width, SCRIPT)) out.add(part.getString());
        return out;
    }

    /**
     * {@code progress} 0..1 of the characters are on the page; each brightens as the hand passes, then dries to ink. While
     * {@code lit} every word flashes full-bright with a glow round each letter.
     */
    private static void write(PoseStack pose, ItemStack stack, float progress, int ticks, boolean lit, float fade, MultiBufferSource buffers) {
        var font = Minecraft.getInstance().font;
        var layout = layout(stack, font);
        var lines = layout.lines();
        int total = lines.stream().mapToInt(String::length).sum();
        int alpha = (int) (255 * fade);
        if (total == 0 || alpha < 4) return;
        float shown = Mth.clamp(progress, 0, 1) * total, perChar = ticks / (float) total;
        float dried = progress >= 0.999F ? 6 : 0;                         // done (or resting written): all ink
        pose.pushPose();
        pose.translate(PAGE_LEFT / 16F, PAGE_TOP / 16F, -0.05F / 16F);
        pose.mulPose(Axis.YP.rotationDegrees(180));                      // read from +x to -x, facing -z with the page
        float s = layout.scale() / 16F / PX;
        pose.scale(s, -s, s);
        var matrix = pose.last().pose();
        int n = 0;
        for (int l = 0; l < lines.size() && n < shown; l++) {
            var line = lines.get(l);
            float x = 0;
            for (int i = 0; i < line.length() && n < shown; i++, n++) {
                char c = line.charAt(i);
                var glyph = Component.literal(String.valueOf(c)).withStyle(SCRIPT);
                if (lit) font.drawInBatch8xOutline(glyph.getVisualOrderText(), x, l * LINE, LIT, HALO, matrix, buffers, LightTexture.FULL_BRIGHT);
                else {
                    float age = (shown - n) * perChar + dried;               // ticks since the hand wrote it
                    int rgb = lerp(Mth.clamp(age / 6F, 0, 1), FRESH, INK);
                    font.drawInBatch(glyph, x, l * LINE, alpha << 24 | rgb, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                }
                // lowercase pairs join: the exit stroke of one letter touches the next one's entry
                boolean joins = i + 1 < line.length() && c >= 'a' && c <= 'z' && line.charAt(i + 1) >= 'a' && line.charAt(i + 1) <= 'z';
                x += font.width(glyph) - (joins ? 1 : 0);
            }
        }
        pose.popPose();
    }

    private static int lerp(float t, int from, int to) {
        int r = (int) Mth.lerp(t, from >> 16 & 255, to >> 16 & 255), g = (int) Mth.lerp(t, from >> 8 & 255, to >> 8 & 255), b = (int) Mth.lerp(t, from & 255, to & 255);
        return r << 16 | g << 8 | b;
    }

    // ---- first person: its owner holds the opening letter up in both hands to read ----
    private static boolean reading(Player player, ItemStack stack) {
        return stack.getItem() instanceof SealedLetterItem && SealedLetterItem.isOpening(stack) && player.getUUID().equals(SealedLetterItem.owner(stack));
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return;
        var hand = reading(player, player.getMainHandItem()) ? InteractionHand.MAIN_HAND : reading(player, player.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
        if (hand == null) return;
        event.setCanceled(true);                                         // both hands hold it
        if (event.getHand() != hand) return;
        var pose = event.getPoseStack();
        CodexBookHands.holdUp(event, 0.1F);                              // held up before the eyes whatever the pitch
        // the open sheet (x -9..9, y 0.5..26.5, centre 13.5) between the hands, page to the reader
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.scale(0.5F, 0.5F, 0.5F);
        pose.translate(0.0F, -13.5F / 16F, 0.0F);                       // (renderItem's -0.5 and GeckoLib's +0.5 cancel out)
        mc.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, player.getItemInHand(hand), ItemDisplayContext.NONE, false, pose,
                event.getMultiBufferSource(), event.getPackedLight());
        pose.popPose();
    }
}
