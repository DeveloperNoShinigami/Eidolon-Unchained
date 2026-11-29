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
import java.util.List;

import static com.bluelotuscoding.eidolonunchained.seer.SealedLetterItem.BURN;
import static com.bluelotuscoding.eidolonunchained.seer.SealedLetterItem.FLASH;
import static com.bluelotuscoding.eidolonunchained.seer.SealedLetterItem.UNFOLD;

/**
 * The sealed letter in every view, and its open sequence, timed from the stack's {@code open_at}/{@code open_len} so every
 * client plays it alike: the open clip cracks the seal and unfolds the sheet while the page starts to glow
 * ({@code sealed_letter_glowmask.png}, additive); an unseen hand writes the prophecy ({@code letter} lines) on the page in
 * the letter's own pixel script (font {@code eidolonunchained:letter}), the newest letters bright as fresh ink; a flash;
 * then it burns (textures {@code sealed_letter_burn_0..7}: charred edges, a burn line with embers, the sheet cut away),
 * full-bright as fire, while the server sends embers and ash. Slots and item frames always show it sealed. Its owner
 * holds it up in both hands in first person, like a map, to read.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
public class SealedLetterRenderer extends GeoItemRenderer<SealedLetterItem> {
    private static final ResourceLocation GLOW = rl("textures/item/sealed_letter_glowmask.png");
    private static final ResourceLocation[] BURNT = new ResourceLocation[8];
    static {
        for (int i = 0; i < BURNT.length; i++) BURNT[i] = rl("textures/item/sealed_letter_burn_" + i + ".png");
    }
    private static final Style SCRIPT = Style.EMPTY.withFont(rl("letter"));
    // The open sheet in model units: x -9..9 (+x is the reader's left), y 0.5..26.5, the page face at z 0 facing -z.
    private static final float PAGE_LEFT = 7.5F, PAGE_TOP = 25F, PAGE_BOTTOM = 1.5F, PX = 8F;   // PX: font pixels per unit
    private static final int WIDTH = 120, LINE = 13;                     // 15 units of line; 13 px line pitch (12 px glyphs)
    private static final int INK = 0x2A0E3A, FRESH = 0xF2DAFF;           // violet-black ink; a just-written letter glows

    public SealedLetterRenderer() {
        super(new DefaultedItemGeoModel<>(rl("sealed_letter")));
        addRenderLayer(new Sequence(this));
    }

    private static ResourceLocation rl(String path) {
        return new ResourceLocation(EidolonUnchained.MOD_ID, path);
    }

    /**
     * Ticks into the open sequence, or -1 (not opening, or shown as an icon). A letter that is never finished here (a
     * stranger's hands, a chest) rests written.
     */
    static float age(ItemStack stack, ItemDisplayContext view) {
        if (stack == null || view == ItemDisplayContext.GUI || view == ItemDisplayContext.FIXED || !SealedLetterItem.isOpening(stack)) return -1;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return -1;
        float a = SealedLetterItem.openAge(stack, mc.level.getGameTime(), mc.getFrameTime());
        int len = stack.getTag().getInt("open_len");
        return a > len + 10 ? len - FLASH - BURN : Math.max(0, a);
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext view, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float a = age(stack, view);
        if (a >= 0 && a >= stack.getTag().getInt("open_len") - FLASH - BURN) light = LightTexture.FULL_BRIGHT;   // flash and fire
        super.renderByItem(stack, view, pose, buffers, light, overlay);
    }

    @Override
    public ResourceLocation getTextureLocation(SealedLetterItem item) {
        float a = age(currentItemStack, renderPerspective);
        if (a < 0) return super.getTextureLocation(item);
        float burn = (a - (currentItemStack.getTag().getInt("open_len") - BURN)) / BURN;
        return burn < 0 ? super.getTextureLocation(item) : BURNT[Math.min(BURNT.length - 1, (int) (burn * BURNT.length))];
    }

    /** Slots and item frames animate apart from the same stack in hand, so they stay sealed (like the codex book). */
    @Override
    public long getInstanceId(SealedLetterItem animatable) {
        long id = super.getInstanceId(animatable);
        return renderPerspective == ItemDisplayContext.GUI || renderPerspective == ItemDisplayContext.FIXED ? ~id : id;
    }

    /** The glow, the flash and the writing, over the animated model. */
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
            // the page glows as it opens, brighter as the hand writes, blazes in the flash, dies as the fire takes it
            float glow = a < UNFOLD ? 0.35F * Mth.clamp((a - 16) / 14F, 0, 1)
                    : a < written ? 0.35F + 0.25F * (a - UNFOLD) / writing
                    : a < burns ? 1F : 1F - Mth.clamp((a - burns) / (BURN * 0.2F), 0, 1);
            if (glow > 0) {
                var glowType = RenderType.eyes(GLOW);
                for (int pass = a >= written && a < burns ? 2 : 1; pass > 0; pass--)   // the flash: twice over
                    r.reRender(model, pose, buffers, item, glowType, buffers.getBuffer(glowType), partialTick, LightTexture.FULL_BRIGHT, overlay, glow, glow, glow, 1);
            }
            if (a >= UNFOLD) {
                float fade = a < burns ? 1 : 1 - Mth.clamp((a - burns) / (BURN * 0.5F), 0, 1);
                write(pose, stack, (a - UNFOLD) / writing, writing, a >= written && a < burns, fade, buffers);
            }
        }
    }

    // ---- the writing ----
    private static String laidOutFor;
    private static List<String> laidOut = List.of();
    private static float laidOutScale = 1;

    /** The letter's lines wrapped to the page; a prophecy too long for it is written smaller. */
    private static List<String> layout(ItemStack stack, Font font) {
        var list = stack.getTag().getList("letter", Tag.TAG_STRING);
        var key = list.toString();
        if (key.equals(laidOutFor)) return laidOut;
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
        laidOutFor = key;
        laidOut = lines;
        laidOutScale = scale;
        return lines;
    }

    private static List<String> wrap(List<String> text, Font font, int width) {
        var out = new ArrayList<String>();
        for (var t : text) for (var part : font.getSplitter().splitLines(t, width, SCRIPT)) out.add(part.getString());
        return out;
    }

    /** {@code progress} 0..1 of the characters are on the page; each brightens as the hand passes, then dries to ink. */
    private static void write(PoseStack pose, ItemStack stack, float progress, int ticks, boolean flash, float fade, MultiBufferSource buffers) {
        var font = Minecraft.getInstance().font;
        var lines = layout(stack, font);
        int total = lines.stream().mapToInt(String::length).sum();
        int alpha = (int) (255 * fade);
        if (total == 0 || alpha < 4) return;
        float shown = Mth.clamp(progress, 0, 1) * total, perChar = ticks / (float) total;
        pose.pushPose();
        pose.translate(PAGE_LEFT / 16F, PAGE_TOP / 16F, -0.05F / 16F);
        pose.mulPose(Axis.YP.rotationDegrees(180));                      // read from +x to -x, facing -z with the page
        float s = laidOutScale / 16F / PX;
        pose.scale(s, -s, s);
        var matrix = pose.last().pose();
        int n = 0;
        for (int l = 0; l < lines.size() && n < shown; l++) {
            var line = lines.get(l);
            float x = 0;
            for (int i = 0; i < line.length() && n < shown; i++, n++) {
                char c = line.charAt(i);
                var glyph = Component.literal(String.valueOf(c)).withStyle(SCRIPT);
                float age = (shown - n) * perChar;                       // ticks since the hand wrote it
                int rgb = flash ? FRESH : lerp(Mth.clamp(age / 6F, 0, 1), FRESH, INK);
                font.drawInBatch(glyph, x, l * LINE, alpha << 24 | rgb, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                // lowercase pairs join: the flick off one letter's foot touches the next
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
