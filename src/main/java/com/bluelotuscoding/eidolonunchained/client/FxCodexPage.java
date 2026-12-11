package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.fx.ChantTimeline;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import elucent.eidolon.codex.CodexGui;
import elucent.eidolon.codex.Page;
import elucent.eidolon.codex.TextPage;
import elucent.eidolon.event.ClientEvents;
import elucent.eidolon.registries.Spells;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code .fxPage(titleKey, spellId)} (and beside every {@code .chantPage}): the chant cast as the game casts it, looping
 * on a dark window in the page. Everything comes from the spell's own data through the game's own code: the
 * {@link ChantTimeline} (a page tick is a game tick) feeds the same chant state syncs the server sends into the same
 * ring state ({@link ChantClient.Rings}); the reader's figure plays the spell's chantAnimation and castAnimation on the
 * same Player Animator layer (or stands plain without it); the ring, the ball and the cast's collapse, release and dip
 * draw through {@link ChantRingRenderer#drawFor}; the castFx starts when the game starts it, its model, decals and
 * billboards through {@link FxClient#drawAt} and its particles on the world's schedule ({@link FxClient#particlesAt}).
 * The camera fits the cast's bounds (the caster, its ring and ball, and the effect's layers), one rule for every spell.
 * The ground is the block the reader stands on, its top face tile by tile in the light where they stand, raised by the
 * effect's light pools as its LIGHT blocks raise the world's, and coloured by the same pools through {@link FxClient#tint};
 * it hides what sinks under it, as the world's does, and ends at a level horizon. The training dummy (a husk
 * without MmmMmmMmmMmm, {@link ChantTimeline#targetType}) stands {@link ChantTimeline#TARGET} ahead: an aimed effect
 * (fx(id).aim(blocks)) lands on it when in range, a ground row (.range) stops at it, as the game's ray has them, and it
 * wobbles (a husk: flashes red) when fxHits' damage spawns reach it.
 */
public class FxCodexPage extends Page {
    /** The window on the page the scene draws in (page coordinates), the space kept free at its edges, the largest zoom. */
    private static final int WX0 = 4, WY0 = 22, WX1 = 124, WY1 = 152, MARGIN = 5;
    private static final float MAX_PX_PER_BLOCK = 40;
    /** The scene's turn (degrees): the figure's feet at the window's lower left, its aim (+Z) to the right and a little away. */
    private static final float PITCH = 18, YAW = 72;
    /** Ticks held after the last of the cast, and the least the cast animation is given, before the loop starts again. */
    private static final int TAIL = 20, CAST_ANIMATION = 30;
    private static final int ID = 0;
    private static final float EYE = 1.62f;
    /** The caster's own bounds (blocks, feet at 0, aim +Z): the body, the ring in front and the ball at the hand. */
    private static final float[] CASTER = {-0.7f, 0, -0.6f, 0.7f, 2.1f, 1.6f};
    /** Blocks of ground drawn past the scene's farthest ground corner, up to the level horizon. */
    private static final float HORIZON = 6;

    private final ResourceLocation spellId;
    private @Nullable ChantTimeline timeline;
    private Object recipesSeen;
    private @Nullable FxClient.Inst fx;
    private int loop = 1;
    // the page's own run of the cast: ring state, the figure's animation layer, ticks run this loop, the loop's first game tick
    private ChantClient.Rings rings = new ChantClient.Rings();
    private Object pa;
    private int done;
    private long epoch = Long.MIN_VALUE;
    private final List<String> played = new ArrayList<>();
    private PlayerModel<?> wide, slim;
    /** The fitted camera: pixels per block and the scene origin's place in the page; the ground's extent; where the effect plays (blocks ahead). */
    private float px = 13.5f, ox = 22, oy = WY1 - 16, fxZ;
    private final float[] bounds = new float[6];
    /** The display-only target ({@link ChantTimeline#TARGET} ahead, facing the caster) and the page tick fxHits first hits it (-1: never). */
    private @Nullable net.minecraft.world.entity.LivingEntity target;
    private int hurtAt = -1, fireTicks;
    /** What the hit deals (its damage file; 0: not given): the training dummy wobbles by it as the game's does. */
    private float hitDamage;

    /** The page draws no title (the chapter names the chant); titleKey is kept for scripts that pass one. */
    public FxCodexPage(ResourceLocation spellId, String titleKey) {
        super(TextPage.BACKGROUND);
        this.spellId = spellId;
    }

    /** Checks: the timeline this page plays (null until it found the spell's chant recipe). */
    public @Nullable ChantTimeline timeline() {
        return timeline;
    }

    /** Checks: the body animations the page's figure was given this loop, in order. */
    public List<String> played() {
        return List.copyOf(played);
    }

    /** Checks: page ticks run in this loop, and the loop's length. */
    public int tick() {
        return done;
    }

    public int loop() {
        return loop;
    }

    /** Starts the loop again from its first tick on the next render. */
    public void restart() {
        epoch = Long.MIN_VALUE;
    }

    private void build(Minecraft mc) {
        var rm = mc.level.getRecipeManager();
        if (rm == recipesSeen && timeline != null) return;
        recipesSeen = rm;
        var spell = Spells.find(spellId);
        timeline = spell == null ? null : ChantTimeline.of(spell, rm);
        var def = timeline == null || timeline.castFx().isEmpty() ? null : com.bluelotuscoding.eidolonunchained.api.FxEffects.DEFS.get(new ResourceLocation(timeline.castFx()));
        // the target ahead, and where the cast plays against it by the game's own rule (FxEffects.ray / aimPoint): an aimed
        // effect lands on it when it stands within range, a ground row stops at its near face, anything else at the feet
        if (target == null || target.level() != mc.level)
            target = ChantTimeline.targetType().create(mc.level) instanceof net.minecraft.world.entity.LivingEntity le ? le : null;
        float half = target == null ? 0.3f : target.getBbWidth() / 2, face = (float) ChantTimeline.TARGET - half;
        float length = def == null || def.range < 0 ? -1 : def.aim ? def.range : Math.min(def.range, face);
        fxZ = def != null && def.aim ? (def.range >= face ? (float) ChantTimeline.TARGET : Math.max(0, def.range)) : 0;
        fx = def == null ? null : FxClient.preview(def.id, def.aim ? -1 : length);
        // its hurt flash: the first of the damage spawns fxHits runs (the same cut) whose cylinder reaches its box
        hurtAt = -1;
        fireTicks = 0;
        hitDamage = 0;
        if (def != null && target != null)
            for (var s : com.bluelotuscoding.eidolonunchained.api.FxEffects.hitSpawns(def, def.aim ? -1 : length, 1)) {
                float cx = s.x() / 16, cy = s.y() / 16, cz = s.z() / 16 + fxZ, rad = s.radius() / 16, tz = (float) ChantTimeline.TARGET;
                float dx = Math.max(Math.abs(cx) - half, 0), dz = Math.max(Math.abs(cz - tz) - half, 0);
                if (dx * dx + dz * dz <= rad * rad && cy < target.getBbHeight() && cy + s.height() / 16 > 0) {
                    hurtAt = timeline == null ? -1 : timeline.fxStart() + (int) Math.ceil(s.tick());
                    fireTicks = (int) Math.ceil(s.fire()) * 20;             // FxHits: setSecondsOnFire(ceil(fire))
                    hitDamage = s.damage() > 0 ? s.damage() : def.spawns().isEmpty() ? 0 : def.spawns().get(0).damage();
                    break;
                }
            }
        fit();
        int end = 0;
        if (timeline != null) {
            var ball = ChantTimeline.ball(timeline.castFx());
            end = timeline.cast() + Math.max(ball != null ? timeline.release() + timeline.flight() + 1 : ChantTimeline.COLLAPSE_PLAIN, CAST_ANIMATION);
            if (fx != null) end = Math.max(end, timeline.fxStart() + Math.max((int) Math.ceil(FxClient.frames(fx) * 20 / FxClient.fps(fx)) + 1, FxClient.particleTicks(fx)));
            if (hurtAt >= 0) end = Math.max(end, hurtAt + fireTicks);                      // the target burns out on the page
        }
        loop = Math.max(1, end + TAIL);
        epoch = Long.MIN_VALUE;
    }

    /** Checks: the fitted scale (pixels per block) and the scene's bounds (blocks). */
    public float scale() {
        return px;
    }

    public float[] bounds() {
        return bounds.clone();
    }

    /** One framing rule for every spell: the caster and the effect's bounds, turned as the scene is, fill the window. */
    private void fit() {
        System.arraycopy(CASTER, 0, bounds, 0, 6);
        if (fx != null) FxClient.bounds(fx, fxZ, bounds);
        if (target != null) {
            float h = target.getBbWidth() / 2, tz = (float) ChantTimeline.TARGET;
            bounds[0] = Math.min(bounds[0], -h); bounds[2] = Math.min(bounds[2], tz - h);
            bounds[3] = Math.max(bounds[3], h); bounds[4] = Math.max(bounds[4], target.getBbHeight()); bounds[5] = Math.max(bounds[5], tz + h);
        }
        var q =new Quaternionf().rotateX((float) Math.toRadians(PITCH)).rotateY((float) Math.toRadians(YAW));
        float x0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y0 = Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (int k = 0; k < 8; k++) {
            var v = q.transform(new Vector3f(bounds[(k & 1) == 0 ? 0 : 3], bounds[(k & 2) == 0 ? 1 : 4], bounds[(k & 4) == 0 ? 2 : 5]));
            x0 = Math.min(x0, v.x); x1 = Math.max(x1, v.x); y0 = Math.min(y0, v.y); y1 = Math.max(y1, v.y);
        }
        px = Math.min(MAX_PX_PER_BLOCK, Math.min((WX1 - WX0 - 2 * MARGIN) / Math.max(0.1f, x1 - x0), (WY1 - WY0 - 2 * MARGIN) / Math.max(0.1f, y1 - y0)));
        ox = (WX0 + WX1) / 2f - px * (x0 + x1) / 2;
        oy = (WY0 + WY1) / 2f + px * (y0 + y1) / 2;
    }

    private void newRun() {
        rings = new ChantClient.Rings();
        pa = ChantClient.PLAYER_ANIMATOR ? ChantPlayerAnimations.page() : null;
        played.clear();
        done = 0;
    }

    /** Page tick {@code k}: the syncs the server sends on that tick, then one tick of the figure's layer. */
    private void step(int k) {
        if (timeline != null) for (var s : timeline.syncs()) {
            if (s.tick() != k) continue;
            rings.set(ID, s.signs(), s.winding(), s.fx(), s.anim(), k, Vec3.ZERO, 0);
            if (pa != null) ChantPlayerAnimations.pagePlay(pa, s.anim(), s.winding() && s.signs().isEmpty());
            if (!s.anim().isEmpty() && (played.isEmpty() || !played.get(played.size() - 1).equals(s.anim()))) played.add(s.anim());
        }
        if (pa != null) ChantPlayerAnimations.pageTick(pa);
    }

    @Override
    public void render(CodexGui gui, @NotNull GuiGraphics g, ResourceLocation bg, int x, int y, int mouseX, int mouseY) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        build(mc);
        long game = mc.level.getGameTime();
        float pt = mc.getFrameTime();
        if (epoch == Long.MIN_VALUE) { epoch = game; newRun(); }
        int now = (int) Math.floorMod(game - epoch, (long) loop);
        if (now < done) newRun();                                   // the loop came round (or the page was away)
        while (done < now) step(done++);

        g.fill(x + WX0, y + WY0, x + WX1, y + WY1, 0xFF0D1015);                      // the offline frames' night
        g.enableScissor(x + WX0, y + WY0, x + WX1, y + WY1);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + ox, y + oy, 150);
        pose.scale(px, -px, px);
        pose.mulPose(Axis.XP.rotationDegrees(PITCH));
        pose.mulPose(Axis.YP.rotationDegrees(YAW));
        // the effect's light this frame, as the world has it (its LIGHT blocks and their colour)
        boolean fxOn = fx != null && timeline != null && now >= timeline.fxStart();
        int ticks = fxOn ? now - timeline.fxStart() : 0;
        float f = (ticks + pt) * (fx == null ? 1 : FxClient.fps(fx)) / 20f;
        List<double[]> pools = new ArrayList<>();
        if (fxOn) FxClient.lightPools(fx, f, 0, 0, fxZ, pools);
        // a level horizon: the ground stops at a line of equal depth, which the unrolled camera draws as a level line
        int top = horizon(pose.last().pose(), y);
        g.enableScissor(x + WX0, top, x + WX1, y + WY1);
        drawGround(mc, pose, pools, groundUnder(pose.last().pose(), x + WX0, top, x + WX1, y + WY1));
        g.disableScissor();
        Lighting.setupForFlatItems();
        float[] arm = drawFigure(mc, pose, pt);
        // the viewer: the inverse of the scene's turn, then half a turn so local +x is the viewer's left as a camera's is
        Quaternionf facing = new Quaternionf().rotateY((float) Math.toRadians(-YAW)).rotateX((float) Math.toRadians(-PITCH)).rotateY((float) Math.PI);
        drawTarget(mc, pose, now, pt);
        Vector3f away = facing.transform(new Vector3f(0, 0, 1));
        if (fxOn) {
            pose.pushPose();
            pose.translate(0, 0, fxZ);
            FxClient.drawAt(fx, f, pose.last().pose(), facing, away);
            FxClient.particlesAt(fx, ticks, pt, pose.last().pose(), facing);
            pose.popPose();
        }
        var view = new ChantRingRenderer.View(pose, facing, facing.transform(new Vector3f(1, 0, 0)), facing.transform(new Vector3f(0, 1, 0)));
        var caster = new ChantRingRenderer.Caster(ID, Vec3.ZERO, Vec3.ZERO, new Vec3(0, 0, 1), EYE, false, arm, 1, now);
        FxClient.POOLS.clear();
        if (ChantRingRenderer.drawFor(view, caster, rings, now, pt)) FxClient.flush();
        pools.addAll(FxClient.POOLS);                               // the ball's light, recorded as it drew
        FxClient.POOLS.clear();
        FxClient.tint(pools, pose.last().pose(), 0, 0, 0, null, 0);
        ClientEvents.getDelayedRender().endBatch();
        Lighting.setupFor3DItems();
        pose.popPose();
        g.disableScissor();
    }

    /**
     * The ground at the feet (y 0): the top face of the block the reader stands on (stone when they stand on none), tile
     * by tile through the game's lightmap at the light where they stand, each corner raised by the lit pools as their
     * LIGHT blocks raise it in the world (level less the blocks walked to it, smoothed over the four tiles a corner
     * touches). It writes depth, as the world's top face does: what sinks under the ground is hidden here too.
     */
    /**
     * The horizon's line on the page: the ground's far edge sits {@link #HORIZON} blocks past the scene's farthest ground
     * corner, along the ground's own depth (every point of one depth draws on one page line, the camera having no roll).
     */
    private int horizon(org.joml.Matrix4f m, int y) {
        var dx = m.transformDirection(new Vector3f(1, 0, 0)); var dz = m.transformDirection(new Vector3f(0, 0, 1));
        float top = Float.MAX_VALUE;
        for (int k = 0; k < 4; k++)
            top = Math.min(top, m.transformPosition(new Vector3f(bounds[(k & 1) == 0 ? 0 : 3], 0, bounds[(k & 2) == 0 ? 2 : 5])).y);
        top -= HORIZON * (float) Math.hypot(dx.y, dz.y);
        return (int) Math.max(y + WY0, Math.min(y + WY1, Math.floor(top)));
    }

    /** The ground tiles (x0, z0, x1, z1) that fill the page window between its top {@code sy0} and bottom: its corners cast down onto the ground. */
    private static int[] groundUnder(org.joml.Matrix4f m, int sx0, int sy0, int sx1, int sy1) {
        var inv = new org.joml.Matrix4f(m).invert();
        var b = inv.transformDirection(new Vector3f(0, 0, 1));
        float x0 = Float.MAX_VALUE, z0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, z1 = -Float.MAX_VALUE;
        for (int k = 0; k < 4; k++) {
            var a = inv.transformPosition(new Vector3f((k & 1) == 0 ? sx0 : sx1, (k & 2) == 0 ? sy0 : sy1, 0));
            float t = Math.abs(b.y) < 1e-6f ? 0 : -a.y / b.y;
            x0 = Math.min(x0, a.x + t * b.x); x1 = Math.max(x1, a.x + t * b.x); z0 = Math.min(z0, a.z + t * b.z); z1 = Math.max(z1, a.z + t * b.z);
        }
        // ponytail: 96 tiles a side at most (a few thousand quads a frame); a tiled quad per light step if a page ever needs more
        return new int[]{Math.max(-48, (int) Math.floor(x0) - 1), Math.max(-48, (int) Math.floor(z0) - 1), Math.min(48, (int) Math.ceil(x1) + 1), Math.min(48, (int) Math.ceil(z1) + 1)};
    }

    private void drawGround(Minecraft mc, PoseStack pose, List<double[]> pools, int[] ext) {
        var level = mc.level;
        var under = mc.player == null ? net.minecraft.core.BlockPos.ZERO : mc.player.blockPosition().below();
        var state = level.getBlockState(under);
        if (!state.isFaceSturdy(level, under, net.minecraft.core.Direction.UP)) state = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var model = mc.getBlockRenderer().getBlockModel(state);
        var quads = model.getQuads(state, net.minecraft.core.Direction.UP, net.minecraft.util.RandomSource.create(42));
        var sprite = quads.isEmpty() ? model.getParticleIcon() : quads.get(0).getSprite();
        int tint = !quads.isEmpty() && quads.get(0).isTinted() ? mc.getBlockColors().getColor(state, level, under, quads.get(0).getTintIndex()) : 0xFFFFFF;
        int r = tint >> 16 & 255, g = tint >> 8 & 255, b = tint & 255;
        var above = under.above();
        int sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, above), lit = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, above);
        int gx0 = ext[0], gz0 = ext[1], gx1 = ext[2], gz1 = ext[3];
        // block light of the air over each tile: the reader's, or a lit pool's level less the blocks walked from it
        int nx = gx1 - gx0 + 2, nz = gz1 - gz0 + 2;
        float[] light = new float[nx * nz];
        for (int i = 0; i < nx; i++)
            for (int k = 0; k < nz; k++) {
                int tx = gx0 - 1 + i, tz = gz0 - 1 + k, best = lit;
                for (double[] p : pools)
                    if (p[7] > 0)
                        best = Math.max(best, Math.round((float) p[3]) - Math.abs(tx - (int) Math.floor(p[0])) - Math.abs((int) Math.floor(p[1])) - Math.abs(tz - (int) Math.floor(p[2])));
                light[i * nz + k] = best;
            }
        var buf = mc.renderBuffers().bufferSource();
        var type = RenderType.text(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
        var vc = buf.getBuffer(type);
        var m = pose.last().pose();
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        int[][] corner = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        for (int tx = gx0; tx < gx1; tx++)
            for (int tz = gz0; tz < gz1; tz++)
                for (int side = 0; side < 2; side++)            // both windings: the page's flipped y turns the face around
                    for (int c = 0; c < 4; c++) {
                        int[] o = corner[side == 0 ? c : 3 - c];
                        int cx = tx + o[0], cz = tz + o[1];
                        // a corner's light: the four tiles around it, as smooth lighting has it
                        int i = cx - gx0 + 1, k = cz - gz0 + 1;
                        float bl = (light[(i - 1) * nz + k - 1] + light[(i - 1) * nz + k] + light[i * nz + k - 1] + light[i * nz + k]) / 4f;
                        int packed = (int) (Math.max(0, Math.min(15, bl)) * 16) | sky * 16 << 16;
                        vc.vertex(m, cx, 0, cz).color(r, g, b, 255).uv(o[0] == 0 ? u0 : u1, o[1] == 0 ? v0 : v1).uv2(packed).endVertex();
                    }
        buf.endBatch(type);
    }

    /**
     * The target, facing the caster, as the world draws it (its renderer and the vanilla fire overlay): red for the ticks
     * a hit leaves it red, burning for the hit's fire ticks with the burn's hurts every second.
     */
    private void drawTarget(Minecraft mc, PoseStack pose, int now, float pt) {
        if (target == null) return;
        target.setYRot(180);
        target.yBodyRot = target.yBodyRotO = target.yHeadRot = target.yHeadRotO = 180;
        target.tickCount = now;
        // the server's burn: setSecondsOnFire on the hit tick, a hurt each 20 ticks after the hit's invulnerability (21, 41, 61)
        int since = hurtAt < 0 ? -1 : now - hurtAt, last = -1;
        target.setRemainingFireTicks(since >= 0 && since < fireTicks ? fireTicks - since : 0);
        for (int t = 0; since >= 0 && t <= since && t < Math.max(1, fireTicks); t += t == 0 ? 21 : 20) last = t;
        if (!dummyWobble(last < 0 ? -1 : since - last, last == 0 ? (hitDamage > 0 ? hitDamage : 4) : 1))
            // the client sets 10 on the hurt event and its own tick takes one off before the first frame: red for 9 ticks
            target.hurtTime = last >= 0 && since - last < 9 ? 9 - (since - last) : 0;
        pose.pushPose();
        pose.translate(0, 0, ChantTimeline.TARGET);
        var buf = mc.renderBuffers().bufferSource();
        mc.getEntityRenderDispatcher().getRenderer(target).render(target, 180, pt, pose, buf, 0xF000F0);
        if (target.displayFireAnimation()) drawFlame(pose, buf, target);
        buf.endBatch();
        pose.popPose();
    }

    private static java.lang.reflect.Field[] wobbleFields;

    /**
     * The training dummy's hit, as its client plays it (TargetDummyEntity): never red; each hurt sets its swing to the
     * damage (the server's message), then every client tick takes 0.8 off it and adds one to its shake until it runs out.
     * The first frame after the hurt is one tick in, as with hurtTime. False when the target is no dummy.
     */
    private boolean dummyWobble(int since, float damage) {
        if (!net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(target.getType()).equals(ChantTimeline.TARGET_DUMMY)) return false;
        try {
            if (wobbleFields == null) {
                var c = target.getClass();
                wobbleFields = new java.lang.reflect.Field[4];
                String[] names = {"prevAnimationPosition", "animationPosition", "prevShakeAmount", "shakeAmount"};
                for (int i = 0; i < 4; i++) (wobbleFields[i] = c.getDeclaredField(names[i])).setAccessible(true);
            }
            float prev = since < 0 ? 0 : Math.max(0, damage - 0.8f * since), cur = since < 0 ? 0 : damage - 0.8f * (since + 1);
            boolean on = cur > 0;
            wobbleFields[0].setFloat(target, prev);
            wobbleFields[1].setFloat(target, on ? cur : 0);
            wobbleFields[2].setFloat(target, since < 0 ? 0 : since);
            wobbleFields[3].setFloat(target, on ? since + 1 : 0);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
        target.hurtTime = 0;
        return true;
    }

    /**
     * Vanilla's on-fire overlay (EntityRenderDispatcher.renderFlame), turned to the page's viewer: vanilla turns it by the
     * world camera's yaw (-yRot), and the page's view is the world's at yRot = YAW - 180. Unculled: the page's y flip
     * mirrors the scene, which would turn the block sheet's culled quads away.
     */
    private static void drawFlame(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buf, net.minecraft.world.entity.Entity e) {
        var s0 = net.minecraft.client.resources.model.ModelBakery.FIRE_0.sprite();
        var s1 = net.minecraft.client.resources.model.ModelBakery.FIRE_1.sprite();
        pose.pushPose();
        float w = e.getBbWidth() * 1.4f, half = 0.5f, h = e.getBbHeight() / w, y = 0, z = 0;
        pose.scale(w, w, w);
        pose.mulPose(Axis.YP.rotationDegrees(180 - YAW));
        pose.translate(0, 0, -0.3f + (int) h * 0.02f);
        var vc = buf.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS));
        var last = pose.last();
        for (int i = 0; h > 0; i++) {
            var s = i % 2 == 0 ? s0 : s1;
            float u0 = s.getU0(), v0 = s.getV0(), u1 = s.getU1(), v1 = s.getV1();
            if (i / 2 % 2 == 0) { float t = u1; u1 = u0; u0 = t; }
            fireVertex(last, vc, half, -y, z, u1, v1);
            fireVertex(last, vc, -half, -y, z, u0, v1);
            fireVertex(last, vc, -half, 1.4f - y, z, u0, v0);
            fireVertex(last, vc, half, 1.4f - y, z, u1, v0);
            h -= 0.45f; y -= 0.45f; half *= 0.9f; z += 0.03f;
        }
        pose.popPose();
    }

    private static void fireVertex(PoseStack.Pose p, com.mojang.blaze3d.vertex.VertexConsumer vc, float x, float y, float z, float u, float v) {
        vc.vertex(p.pose(), x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(0, 10).uv2(240).normal(p.normal(), 0, 1, 0).endVertex();
    }

    /** Checks: the page tick the target is first hit (-1: never), and where the effect plays (blocks ahead). */
    public int hurtAt() {
        return hurtAt;
    }

    public float fxZ() {
        return fxZ;
    }

    /** The reader's figure (their skin) facing +Z, posed by the chant's animations; returns its right arm's pose for the ball. */
    private float[] drawFigure(Minecraft mc, PoseStack pose, float pt) {
        var player = mc.player;
        boolean isSlim = player != null && "slim".equals(player.getModelName());
        if (wide == null) {
            wide = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
            slim = new PlayerModel<>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }
        var model = isSlim ? slim : wide;
        ResourceLocation skin = player != null ? player.getSkinTextureLocation() : DefaultPlayerSkin.getDefaultSkin();
        model.young = false;
        model.crouching = false;
        model.riding = false;
        for (var part : List.of(model.head, model.hat, model.body, model.jacket, model.rightArm, model.rightSleeve, model.leftArm,
                model.leftSleeve, model.rightLeg, model.rightPants, model.leftLeg, model.leftPants)) part.resetPose();
        pose.pushPose();
        // LivingEntityRenderer for a body facing +Z: turn 180 (Player Animator's body transform goes here), flip, the model's offset
        pose.mulPose(Axis.YP.rotationDegrees(180));
        if (pa != null) ChantPlayerAnimations.pagePose(pa, model, pt, pose);
        pose.scale(-0.9375f, -0.9375f, 0.9375f);
        pose.translate(0, -1.501f, 0);
        var buf = mc.renderBuffers().bufferSource();
        model.renderToBuffer(pose, buf.getBuffer(RenderType.entityTranslucent(skin)), 0xF000F0, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        buf.endBatch();
        pose.popPose();
        return new float[]{model.rightArm.xRot, model.rightArm.yRot, model.rightArm.zRot, 0};
    }
}
