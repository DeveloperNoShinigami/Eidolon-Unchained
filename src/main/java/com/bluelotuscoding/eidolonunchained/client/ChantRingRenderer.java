package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.fx.ChantTimeline;
import com.bluelotuscoding.eidolonunchained.fx.FxBall;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import elucent.eidolon.Eidolon;
import elucent.eidolon.api.spells.Sign;
import elucent.eidolon.event.ClientEvents;
import elucent.eidolon.registries.Signs;
import elucent.eidolon.util.RenderUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The chant ring (D41), drawn around every caster whose signs the server synced ({@link ChantClient#RINGS}): the same
 * picture Eidolon's {@code ChantCasterRenderer} draws for its chanter entity, and the old Eidolon Unchained branch's
 * {@code PlayerChantCasterRenderer} drew around the player â€” sign sprites on a circle in front of the caster, a small
 * ring behind each sign, and two colour-blended beam rings that grow with the sequence. Uses Eidolon's delayed render
 * buffer and its glowing particle render type, so it blends like Eidolon's own effects.
 * <p>
 * With a chant ball ({@link ChantClient#BALLS}, a castFx with an {@link FxBall}) the cast is one chain (effect-logic
 * 3.13): the ball floats in front of the casting hand and grows with each sign, each new sign's light runs into it; on
 * the cast the ring's signs collapse into it, it leaves on the cast animation's release tick and arcs down into the
 * ground at the dip point, where the effect's dip burst and ice row start.
 * <p>
 * Everything is drawn from a {@link View} and a {@link Caster}, so the codex fx page draws its figure's ring, ball and
 * ending through {@link #drawFor} exactly as the world does.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
public final class ChantRingRenderer {
    private ChantRingRenderer() {
    }

    /** Where it is drawn: the pose (world: the camera's view), billboards' facing and the viewer's left and up in that space. */
    public record View(PoseStack pose, Quaternionf facing, Vector3f left, Vector3f up) {
    }

    /**
     * Who chants, in the view's space: {@code origin} is that space's origin in world terms (the camera; a page: none),
     * {@code feet} and {@code look} the caster's, {@code arm} the casting arm's pose at its last model render (right arm
     * x, y, z rotation in radians, body yaw in degrees; null = not rendered lately), {@code scale} its size against a
     * player, {@code age} its ticks (the ring's shimmer and wind-up pulse).
     */
    public record Caster(int id, Vec3 origin, Vec3 feet, Vec3 look, float eye, boolean firstPerson, @Nullable float[] arm, float scale, float age) {
        static Caster of(LivingEntity e, float pt) {
            var mc = Minecraft.getInstance();
            var cam = mc.gameRenderer.getMainCamera().getPosition();
            Vec3 feet = new Vec3(Mth.lerp(pt, e.xOld, e.getX()) - cam.x, Mth.lerp(pt, e.yOld, e.getY()) - cam.y, Mth.lerp(pt, e.zOld, e.getZ()) - cam.z);
            float[] arm = ARMS.get(e.getId());
            if (arm != null && mc.level.getGameTime() - (long) arm[4] > 2) arm = null;
            return new Caster(e.getId(), cam, feet, ChantRingRenderer.look(e, pt), e.getEyeHeight(), e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson(),
                    arm, e.getBbHeight() / 1.8f, e.tickCount);
        }
    }

    /** The casting arm's pose at each player's last render: right arm x, y, z rotation (radians), body yaw (degrees), game time. */
    private static final Map<Integer, float[]> ARMS = new HashMap<>();

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Post event) {
        if (ChantClient.BALLS.isEmpty() && ChantClient.ENDINGS.isEmpty()) return;
        var p = event.getEntity();
        if (!ChantClient.BALLS.containsKey(p.getId()) && !ChantClient.ENDINGS.containsKey(p.getId())) return;
        var arm = event.getRenderer().getModel().rightArm;
        float pt = event.getPartialTick();
        ARMS.put(p.getId(), new float[]{arm.xRot, arm.yRot, arm.zRot, Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot), p.level().getGameTime()});
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        var w = ChantClient.WORLD;
        if (mc.level == null || mc.player == null || w.rings.isEmpty() && w.endings.isEmpty()) return;
        float pt = event.getPartialTick();
        var camera = event.getCamera();
        var view = new View(event.getPoseStack(), camera.rotation(), camera.getLeftVector(), camera.getUpVector());
        var ids = new HashSet<>(w.rings.keySet());
        ids.addAll(w.endings.keySet());
        boolean balls = false;
        for (int id : ids) {
            if (!(mc.level.getEntity(id) instanceof LivingEntity caster)) { w.rings.remove(id); w.endings.remove(id); continue; }
            if (!caster.isAlive()) w.rings.remove(id);
            balls |= drawFor(view, Caster.of(caster, pt), w, mc.level.getGameTime(), pt);
        }
        if (balls) FxClient.flush();
    }

    /**
     * One caster's ring, ball and ending from {@code rings} at view tick {@code now} plus {@code pt}: the world's
     * renderer and the codex fx page both draw through here. True when it drew ball glows (flush FxClient).
     */
    public static boolean drawFor(View v, Caster c, ChantClient.Rings rings, long now, float pt) {
        boolean balls = false;
        var ids = rings.rings.get(c.id());
        if (ids != null) {
            float pulse = rings.winding.contains(c.id()) ? 0.75f + 0.25f * Mth.sin(c.age() * 0.6f) : 1f;
            draw(v, c, ids, pulse, 1, 0);
            var ball = rings.balls.get(c.id());
            if (ball != null) balls |= chargeBall(v, c, ball, ids, now - ball.since() + pt);
        }
        // a ring that just ended: a cast one collapses into its ball and the ball is thrown (or, without a ball, its
        // signs fold into the centre); a failed one fades while drifting forward and widening (Eidolon's chanter)
        var end = rings.endings.get(c.id());
        if (end != null) {
            float age = now - end.start() + pt;
            float left = 1 - age / end.ticks();
            if (left <= 0) rings.endings.remove(c.id());
            else if (end.ball() != null) balls |= castBall(v, c, end, age);
            else if (end.cast()) collapse(v, c, end.signs(), Math.min(1, age / ChantTimeline.COLLAPSE_PLAIN), null);
            else {
                float a = left * left;
                draw(v, c, end.signs(), a * a, 1, 1 - a * a);
            }
        }
        return balls;
    }

    // ---------------------------------------------------------------- the ball

    /** During the chant: the ball at the hand, one eased step per sign, and the newest sign's light running into it. */
    private static boolean chargeBall(View v, Caster c, ChantClient.Ball ball, List<String> ids, float since) {
        FxBall data = ball.data();
        if (data == null) return false;
        Vec3 at = ballAt(c, data);
        var fx = ResourceLocation.tryParse(ball.fx());
        float size = data.size(ids.size(), since);
        drawBall(v, c, fx, data, at, size, 1);
        if (since < data.feed()) {
            // the newest sign's light: from its place on the ring into the ball, in the sign's colour
            var s = ids.isEmpty() ? null : Signs.find(ResourceLocation.tryParse(ids.get(ids.size() - 1)));
            if (s != null) {
                float u = since / data.feed(), e = u * u;
                Vec3 from = slot(c, ids.size() - 1, ids.size());
                Vec3 p = from.lerp(at, e);
                float k = 1 - 0.5f * e;
                FxClient.glow(fx, data.glow(), (float) p.x, (float) p.y, (float) p.z, 0.22f * k, s.getRed() * k, s.getGreen() * k, s.getBlue() * k,
                        v.pose().last().pose(), v.facing());
            }
        }
        return true;
    }

    /** After the cast: the signs collapse into the ball, it holds at the hand until the release tick, then arcs down to the dip. */
    private static boolean castBall(View v, Caster c, ChantClient.Ending end, float age) {
        FxBall data = end.ball().data();
        if (data == null) return false;
        var fx = ResourceLocation.tryParse(end.ball().fx());
        var o = c.origin();
        float full = data.size(end.signs().size(), 1e3f);
        float u = data.collapse() <= 0 ? 1 : Math.min(1, age / data.collapse());
        if (age < end.release()) {
            Vec3 at = ballAt(c, data);
            if (u < 1) collapse(v, c, end.signs(), u, at);
            // swells as the signs arrive
            drawBall(v, c, fx, data, at, full * (1 + 0.2f * u * u), 1);
            Vec3 w = at.add(o);
            end.launch()[0] = w.x; end.launch()[1] = w.y; end.launch()[2] = w.z;
            return true;
        }
        float f = Math.min(1, (age - end.release()) / Math.max(1, end.flight()));
        if (f >= 1) return false;                         // in the ground: the effect's dip burst takes over
        double[] p = data.flight(end.launch(), new double[]{end.dip().x, end.dip().y, end.dip().z}, f * f * 0.35f + f * 0.65f);
        Vec3 at = new Vec3(p[0] - o.x, p[1] - o.y, p[2] - o.z);
        float size = full * 1.2f * (1 - 0.35f * f);
        // a short tail along the path just flown
        for (int k = 3; k >= 1; k--) {
            float g = Math.max(0, f - k * 0.1f);
            double[] q = data.flight(end.launch(), new double[]{end.dip().x, end.dip().y, end.dip().z}, g * g * 0.35f + g * 0.65f);
            float fade = 0.45f * (1 - k / 4f);
            FxClient.glow(fx, data.glow(), (float) (q[0] - o.x), (float) (q[1] - o.y), (float) (q[2] - o.z), size * (1.4f - 0.25f * k),
                    data.color()[0] * fade, data.color()[1] * fade, data.color()[2] * fade, v.pose().last().pose(), v.facing());
        }
        drawBall(v, c, fx, data, at, size, 1);
        return true;
    }

    private static void drawBall(View v, Caster cs, ResourceLocation fx, FxBall data, Vec3 at, float size, float alpha) {
        var view = v.pose().last().pose();
        float[] c = data.color();
        // its light follows it (no LIGHT block: it moves), in the effect's light colour; FxClient.tint draws it
        FxClient.ballLight(fx, at.x + cs.origin().x, at.y + cs.origin().y, at.z + cs.origin().z, Math.min(10, 3 + size * 16) * alpha);
        double len = at.length();   // a step toward the viewer so the ball reads in front of the ring's signs
        if (len > 1) at = at.scale(1 - 0.2 / len);
        float g = 0.6f * alpha;
        FxClient.glow(fx, data.glow(), (float) at.x, (float) at.y, (float) at.z, size * 1.25f, c[0] * g, c[1] * g, c[2] * g, view, v.facing());
        float w = 0.9f * alpha;   // the core: the colour toward white
        FxClient.glow(fx, data.core(), (float) at.x, (float) at.y, (float) at.z, size * 0.55f,
                (0.5f + 0.5f * c[0]) * w, (0.5f + 0.5f * c[1]) * w, (0.5f + 0.5f * c[2]) * w, view, v.facing());
    }

    /**
     * The ball's place (view space): in front of the casting hand along the arm when the caster's model rendered lately
     * (any body animation), in first person below and right of the crosshair, else the file's hold point.
     */
    static Vec3 ballAt(Caster c, FxBall data) {
        Vec3 look = c.look();
        float yaw = (float) Mth.atan2(look.x, look.z);
        Vec3 right = new Vec3(-Math.cos(yaw), 0, Math.sin(yaw));
        if (c.firstPerson()) return c.feet().add(0, c.eye() - 0.22, 0).add(look.scale(1.45)).add(right.scale(0.2));
        float[] arm = c.arm();
        if (arm == null) {
            float[] h = data.hold();
            return c.feet().add(0, h[1], 0).add(right.scale(h[0])).add(look.scale(h[2]));
        }
        // the player model: right arm pivot (-5, 2, 0) px, the hand's centre (-1, 10) down the arm, plus reach along it;
        // the renderer turns model space by 180 - body yaw, flips x and y, scales by 15/16 and drops 1.501
        float s = c.scale();
        Vector3f v = new Vector3f(-1, 10 + data.reach() * 16 / 0.9375f, 0);
        new Quaternionf().rotationZYX(arm[2], arm[1], arm[0]).transform(v);
        v.add(-5, 2, 0).div(16).add(0, -1.501f, 0).mul(-0.9375f * s, -0.9375f * s, 0.9375f * s);
        new Quaternionf().rotationY((float) Math.toRadians(180 - arm[3])).transform(v);
        return c.feet().add(v.x, v.y, v.z);
    }

    private static Vec3 look(LivingEntity caster, float pt) {
        return caster instanceof Mob m ? Vec3.directionFromRotation(Mth.lerp(pt, m.xRotO, m.getXRot()), Mth.lerp(pt, m.yHeadRotO, m.yHeadRot)).normalize()
                : caster.getViewVector(pt);
    }

    /** The ring's centre minus look and 0.5 up (render() adds them): in own view on the crosshair, else a little below the eyes. */
    private static Vec3 ringOrigin(Caster c) {
        return c.firstPerson() ? c.feet().add(c.look().scale(0.9)).add(0, c.eye() - 0.5, 0) : c.feet().add(0, c.eye() - 0.85, 0);
    }

    /** Sign {@code i} of {@code n}'s place on the ring (view space), the geometry of {@link #draw} and {@link #render}. */
    private static Vec3 slot(Caster c, int i, int n) {
        Vec3 look = c.look();
        float yaw = (float) Mth.atan2(look.x, look.z);
        Vec3 left = new Vec3(Math.cos(yaw), 0, -Math.sin(yaw)), up = left.cross(look);
        int sz = Math.max(0, n - 1);
        float r = sz > 0 ? Math.max(0.5f, Mth.sqrt(sz) * 0.4f) : 0;
        float an = -Mth.PI / 2 - i * 2 * Mth.PI / n;
        return ringOrigin(c).add(look).add(0, 0.5, 0).add(left.scale(r * Mth.cos(an))).add(up.scale(r * Mth.sin(an)));
    }

    private static List<Sign> signs(List<String> ids) {
        var signs = new ArrayList<Sign>();
        for (var id : ids) { var s = Signs.find(ResourceLocation.tryParse(id)); if (s != null) signs.add(s); }
        return signs;
    }

    /** The cast ring folding in: beams fading, each sign shrinking along an eased line into {@code into} (view space; null = the ring's centre). */
    private static void collapse(View v, Caster c, List<String> ids, float u, @Nullable Vec3 into) {
        var mc = Minecraft.getInstance();
        var signs = signs(ids);
        if (signs.isEmpty() || u >= 1) return;
        var pose = v.pose();
        Vec3 o = ringOrigin(c);
        pose.pushPose();
        pose.translate(o.x, o.y, o.z);
        render(pose, c.age(), signs, c.look(), (1 - u) * (1 - u), 0, false);
        pose.popPose();
        float e = u * u * (3 - 2 * u);
        float half = 0.25f * (1 - 0.7f * e);
        Vector3f dx = new Vector3f(v.left()).mul(half), dy = new Vector3f(v.up()).mul(half);
        VertexConsumer sb = ClientEvents.getDelayedRender().getBuffer(RenderUtil.GLOWING_BLOCK_PARTICLE);
        var m = pose.last().pose();
        for (int i = 0; i < signs.size(); i++) {
            Sign s = signs.get(i);
            Vec3 from = slot(c, i, signs.size());
            Vec3 to = into != null ? into : slot(c, 0, 1);
            Vec3 p = from.lerp(to, e);
            Vector3f at = new Vector3f((float) p.x, (float) p.y, (float) p.z);
            TextureAtlasSprite spr = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(s.getSprite());
            for (int j = 0; j < 4; j++) quad(sb, m, at, dx, dy, spr, s.getRed(), s.getGreen(), s.getBlue(), 1 - 0.4f * e, j % 2 == 1);
        }
    }

    // ---------------------------------------------------------------- the ring

    private static void draw(View v, Caster c, List<String> ids, float alphaMod, int passes, float drift) {
        var signs = signs(ids);
        if (signs.isEmpty()) return;
        var pose = v.pose();
        Vec3 o = ringOrigin(c);
        pose.pushPose();
        pose.translate(o.x, o.y, o.z);
        for (int i = 0; i < passes; i++) render(pose, c.age(), signs, c.look(), alphaMod, drift);
        pose.popPose();
    }

    /** Port of Eidolon's ChantCasterRenderer geometry, centred on the caster; {@code drift} (0..1) is its failing ring's push out. */
    public static void render(PoseStack pose, float age, List<Sign> signs, Vec3 look, float alphaMod, float drift) {
        render(pose, age, signs, look, alphaMod, drift, true);
    }

    private static void render(PoseStack pose, float age, List<Sign> signs, Vec3 look, float alphaMod, float drift, boolean drawSigns) {
        var mc = Minecraft.getInstance();
        VertexConsumer sb = ClientEvents.getDelayedRender().getBuffer(RenderUtil.GLOWING_BLOCK_PARTICLE);
        TextureAtlasSprite beam = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(new ResourceLocation(Eidolon.MODID, "particle/beam"));
        TextureAtlasSprite ring = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(new ResourceLocation(Eidolon.MODID, "particle/ring"));
        float yaw = (float) Mth.atan2(look.x, look.z);
        Vec3 left = new Vec3(Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = left.cross(look);
        // larger than Eidolon's chanter ring (radius sqrt(n-1)/4, signs 0.175): that one floats in the open, this one sits at the
        // caster and has to read past their own head in third person and against daylight (additive glow fades on bright skies)
        int sz = Math.max(0, signs.size() - 1);
        float r = Mth.sqrt(sz) * 0.4f;
        if (sz > 0) r = Math.max(0.5f, r);
        r += 0.25f * drift;
        Vec3 center = look.add(0, 0.5f, 0).add(look.scale(drift));
        var m = pose.last().pose();

        int i = 0;
        if (drawSigns) for (Sign s : signs) {
            float a = -Mth.PI / 2 - i * 2 * Mth.PI / signs.size();
            float sa = Mth.sin(a), ca = Mth.cos(a);
            Vec3 od = center.add(left.scale(r * ca)).add(up.scale(r * sa));
            Vec3 dxd = left.scale(0.25), dyd = up.scale(0.25);
            Vector3f o = new Vector3f((float) od.x, (float) od.y, (float) od.z);
            Vector3f dx = new Vector3f((float) dxd.x, (float) dxd.y, (float) dxd.z);
            Vector3f dy = new Vector3f((float) dyd.x, (float) dyd.y, (float) dyd.z);
            TextureAtlasSprite spr = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(s.getSprite());
            float bright = Mth.clamp(Mth.sin(a + Mth.TWO_PI * age / 20), 0, 1);
            bright *= bright;
            bright = 0.6f + 0.4f * bright;
            for (int j = 0; j < 4; j++) quad(sb, m, o, dx, dy, spr, s.getRed(), s.getGreen(), s.getBlue(), bright * alphaMod, j % 2 == 1);   // twice per side: additive, so brighter
            dx.mul(1.75f);
            dy.mul(1.75f);
            quad(sb, m, o, dx, dy, ring, s.getRed(), s.getGreen(), s.getBlue(), alphaMod * 0.5f, false);
            quad(sb, m, o, dx, dy, ring, s.getRed(), s.getGreen(), s.getBlue(), alphaMod * 0.5f, true);
            i++;
        }

        // the two beam rings, colour-blended between neighbouring signs (Eidolon's "building" look)
        Iterator<Sign> iter = signs.iterator();
        Sign cur = null, next = signs.get(signs.size() - 1);
        float rr = r + 0.1375f, rr2 = rr + 0.2f, rs = r - 0.3f, rs2 = rs + 0.2f;
        int steps = Math.max(24, signs.size() * 4);
        if (steps % signs.size() != 0) steps += signs.size() - steps % signs.size();
        int periodicity = Math.max(4, steps / signs.size());
        for (i = 0; i < steps; i++) {
            if (i % periodicity == 0) {
                cur = next;
                next = iter.next();
                if (!iter.hasNext()) iter = signs.iterator();
            }
            float a1 = -Mth.PI / 2 - (i - periodicity) * Mth.TWO_PI / steps, a2 = -Mth.PI / 2 - (i - periodicity + 1) * Mth.TWO_PI / steps;
            float f1 = (i % periodicity) / (float) periodicity, f2 = (i % periodicity + 1) / (float) periodicity;
            float r1 = Mth.lerp(f1, cur.getRed(), next.getRed()), r2 = Mth.lerp(f2, cur.getRed(), next.getRed());
            float g1 = Mth.lerp(f1, cur.getGreen(), next.getGreen()), g2 = Mth.lerp(f2, cur.getGreen(), next.getGreen());
            float b1 = Mth.lerp(f1, cur.getBlue(), next.getBlue()), b2 = Mth.lerp(f2, cur.getBlue(), next.getBlue());
            band(sb, m, center, left, up, rr, rr2, a1, a2, beam, r1, g1, b1, r2, g2, b2, alphaMod * 0.8f);
            band(sb, m, center, left, up, rs, rs2, a1, a2, beam, r1, g1, b1, r2, g2, b2, alphaMod * 0.8f);
        }
    }

    private static void quad(VertexConsumer sb, org.joml.Matrix4f m, Vector3f o, Vector3f dx, Vector3f dy, TextureAtlasSprite spr,
                             float r, float g, float b, float a, boolean back) {
        if (!back) {
            v(sb, m, o.x() - dx.x() + dy.x(), o.y() - dx.y() + dy.y(), o.z() - dx.z() + dy.z(), spr.getU1(), spr.getV1(), r, g, b, a);
            v(sb, m, o.x() - dx.x() - dy.x(), o.y() - dx.y() - dy.y(), o.z() - dx.z() - dy.z(), spr.getU1(), spr.getV0(), r, g, b, a);
            v(sb, m, o.x() + dx.x() - dy.x(), o.y() + dx.y() - dy.y(), o.z() + dx.z() - dy.z(), spr.getU0(), spr.getV0(), r, g, b, a);
            v(sb, m, o.x() + dx.x() + dy.x(), o.y() + dx.y() + dy.y(), o.z() + dx.z() + dy.z(), spr.getU0(), spr.getV1(), r, g, b, a);
        } else {
            v(sb, m, o.x() + dx.x() + dy.x(), o.y() + dx.y() + dy.y(), o.z() + dx.z() + dy.z(), spr.getU1(), spr.getV1(), r, g, b, a);
            v(sb, m, o.x() + dx.x() - dy.x(), o.y() + dx.y() - dy.y(), o.z() + dx.z() - dy.z(), spr.getU1(), spr.getV0(), r, g, b, a);
            v(sb, m, o.x() - dx.x() - dy.x(), o.y() - dx.y() - dy.y(), o.z() - dx.z() - dy.z(), spr.getU0(), spr.getV0(), r, g, b, a);
            v(sb, m, o.x() - dx.x() + dy.x(), o.y() - dx.y() + dy.y(), o.z() - dx.z() + dy.z(), spr.getU0(), spr.getV1(), r, g, b, a);
        }
    }

    private static void band(VertexConsumer sb, org.joml.Matrix4f m, Vec3 center, Vec3 left, Vec3 up, float ri, float ro, float a1, float a2,
                             TextureAtlasSprite beam, float r1, float g1, float b1, float r2, float g2, float b2, float a) {
        float sa1 = Mth.sin(a1), ca1 = Mth.cos(a1), sa2 = Mth.sin(a2), ca2 = Mth.cos(a2);
        Vec3 id1 = center.add(left.scale(ri * ca1)).add(up.scale(ri * sa1));
        Vec3 id2 = center.add(left.scale(ri * ca2)).add(up.scale(ri * sa2));
        Vec3 od1 = center.add(left.scale(ro * ca1)).add(up.scale(ro * sa1));
        Vec3 od2 = center.add(left.scale(ro * ca2)).add(up.scale(ro * sa2));
        v(sb, m, (float) od1.x, (float) od1.y, (float) od1.z, beam.getU1(), beam.getV1(), r1, g1, b1, a);
        v(sb, m, (float) od2.x, (float) od2.y, (float) od2.z, beam.getU0(), beam.getV1(), r2, g2, b2, a);
        v(sb, m, (float) id2.x, (float) id2.y, (float) id2.z, beam.getU0(), beam.getV0(), r2, g2, b2, a);
        v(sb, m, (float) id1.x, (float) id1.y, (float) id1.z, beam.getU1(), beam.getV0(), r1, g1, b1, a);
        v(sb, m, (float) od2.x, (float) od2.y, (float) od2.z, beam.getU1(), beam.getV1(), r2, g2, b2, a);
        v(sb, m, (float) od1.x, (float) od1.y, (float) od1.z, beam.getU0(), beam.getV1(), r1, g1, b1, a);
        v(sb, m, (float) id1.x, (float) id1.y, (float) id1.z, beam.getU0(), beam.getV0(), r1, g1, b1, a);
        v(sb, m, (float) id2.x, (float) id2.y, (float) id2.z, beam.getU1(), beam.getV0(), r2, g2, b2, a);
    }

    private static void v(VertexConsumer sb, org.joml.Matrix4f m, float x, float y, float z, float u, float vv, float r, float g, float b, float a) {
        sb.vertex(m, x, y, z).uv(u, vv).color(r, g, b, a).uv2(0).endVertex();
    }
}
