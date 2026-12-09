package com.bluelotuscoding.eidolonunchained.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import elucent.eidolon.client.particle.GlowParticleRenderType;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;

/**
 * One particle of an fx preset (particles.preset.json): its sprite set flipbook (age / loop / random), additive, alpha or
 * cut-out sheet, full-bright light, size and alpha over life, drag then gravity per tick and landing chips, as
 * cast_frames simulates them. Spawned on the client only (no registered type: nothing sends it over the network).
 */
public final class FxParticle extends TextureSheetParticle {
    /** Live fx particles in the client, for the global cap. */
    public static int LIVE;

    private final FxClient.Part part;
    private final FxClient.Inst owner;
    private final float baseSize, fall, spin;
    private final int pick;

    FxParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, FxClient.Part part, float life,
               float size, float scale, int pick, float spin, FxClient.Inst owner) {
        super(level, x, y, z);
        this.part = part;
        this.owner = owner;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.lifetime = Math.max(1, Math.round(life));
        this.baseSize = size * scale;
        this.quadSize = baseSize;
        this.fall = part.gravity * scale;
        this.spin = spin;
        this.pick = pick;
        this.gravity = 0;
        this.hasPhysics = part.collide;
        this.setSize(Math.max(0.02f, baseSize * 2), Math.max(0.02f, baseSize * 2));
        this.rCol = this.gCol = this.bCol = 1f;
        frame();
        LIVE++;
        if (owner != null) owner.live++;
    }

    // ---- locked to a hexblade's blade (BladeFrame): placed from the blade's live frame every frame, never moved by ticks ----
    private long blade;
    private boolean locked;
    private float lt, lu, ld, flow, bias, drift;

    /**
     * Lock to blade {@code id} at {@code t} along, {@code u} across, {@code d} off its face; {@code flow}: t gained per
     * tick; {@code bias}: blocks toward the camera when drawn; {@code drift}: u gained per tick.
     */
    FxParticle lock(long id, float t, float u, float d, float flow, float bias, float drift) {
        this.bias = bias;
        this.drift = drift;
        this.blade = id;
        this.locked = true;
        this.lt = t;
        this.lu = u;
        this.ld = d;
        this.flow = flow;
        place(0);
        return this;
    }

    private boolean place(float pt) {
        BladeFrame f = BladeFrame.FRAMES.get(blade);
        if (f == null) return false;
        Vec3 p = f.drawn(lt + flow * (age + pt), lu + drift * (age + pt), ld, net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera());
        this.setPos(p.x, p.y, p.z);   // moves the box too: culling and sorting follow the blade
        this.xo = p.x;
        this.yo = p.y;
        this.zo = p.z;
        return true;
    }

    /** Locked: the frustum test runs on last tick's box before render places it on the moving blade, so never cull it. */
    @Override
    public boolean shouldCull() {
        return !locked;
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float pt) {
        if (locked && (!place(pt) || lt + flow * (age + pt) > 1)) return;   // past the tip: gone
        if (locked && bias != 0) {   // toward the camera: an outline drawn over the core it sits on
            Vec3 c = camera.getPosition(), to = c.subtract(x, y, z);
            double len = to.length();
            if (len > 1e-4) { to = to.scale(Math.min(bias, len * 0.5) / len); x += to.x; y += to.y; z += to.z; xo = x; yo = y; zo = z; }
        }
        if (locked && part.stretch > 0 && streak(buffer, camera, pt)) return;
        super.render(buffer, camera, pt);
    }

    /**
     * A streak: the sprite lies along the blade (its length on the sprite's v), turned to face the camera about that line,
     * fading out over the last 15 % before the tip. False when the blade has no direction here (then a plain quad).
     */
    private boolean streak(VertexConsumer buffer, Camera camera, float pt) {
        BladeFrame f = BladeFrame.FRAMES.get(blade);
        float t = lt + flow * (age + pt), u = lu + drift * (age + pt);
        Vec3 axis = f.point(t + 0.02, u, ld).subtract(f.point(t - 0.02, u, ld));
        Vec3 cam = camera.getPosition(), c = new Vec3(x, y, z).subtract(cam);
        Vec3 side = axis.cross(c);
        if (axis.lengthSqr() < 1e-10 || side.lengthSqr() < 1e-10) return false;
        float s = getQuadSize(pt);
        Vec3 l = axis.normalize().scale(s * part.stretch), w = side.normalize().scale(s);
        float a = alpha * Math.min(1f, (1f - t) / 0.15f);
        float u0 = getU0(), u1 = getU1(), v0 = getV0(), v1 = getV1();
        int light = getLightColor(pt);
        Vec3[] corner = {c.subtract(l).subtract(w), c.add(l).subtract(w), c.add(l).add(w), c.subtract(l).add(w)};
        float[][] uv = {{u0, v1}, {u0, v0}, {u1, v0}, {u1, v1}};   // v0 (the sprite's top) toward the tip
        for (int k = 0; k < 4; k++)
            buffer.vertex(corner[k].x, corner[k].y, corner[k].z).uv(uv[k][0], uv[k][1]).color(rCol, gCol, bCol, a).uv2(light).endVertex();
        return true;
    }

    @Override
    public void tick() {
        if (locked) {
            BladeFrame f = BladeFrame.FRAMES.get(blade);
            // the blade is no longer drawn (put away, out of view for a while): its particles go with it
            if (this.age++ >= this.lifetime || f == null || level.getGameTime() - f.tick > 2) {
                this.remove();
                return;
            }
            this.oRoll = this.roll;
            this.roll += spin;
            frame();
            place(0);
            return;
        }
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        this.oRoll = this.roll;
        if (this.age++ >= this.lifetime) {
            this.remove();
            return;
        }
        this.move(this.xd, this.yd, this.zd);
        double[] v = {this.xd, this.yd, this.zd};
        afterMove(part, fall, this.hasPhysics && this.onGround, v);
        this.xd = v[0];
        this.yd = v[1];
        this.zd = v[2];
        this.roll += spin;
        frame();
    }

    // ---- one particle's rules, shared with the codex page's own simulation (FxClient.particlesAt) ----

    /** After a tick's move: drag, then gravity; on the ground it skids (half speed) and stops falling. */
    static void afterMove(FxClient.Part part, float fall, boolean grounded, double[] v) {
        float d = part.drag;
        v[0] *= d;
        v[1] = v[1] * d - fall;
        v[2] *= d;
        if (grounded) {
            v[0] *= 0.5;
            v[2] *= 0.5;
            v[1] = 0;
        }
    }

    /** The flipbook frame at {@code age} of {@code lifetime}: over its life, looping, or a random fixed one. */
    static int sprite(FxClient.Part part, int n, int age, int lifetime, int pick) {
        float u = Math.min(1f, (float) age / lifetime);
        return part.frames == 1 ? Math.min(n - 1, (int) (u * n)) : part.frames == 2 ? (age / Math.max(1, part.frameTicks)) % n : pick % n;
    }

    static float alpha(FxClient.Part part, int age, int lifetime) {
        float u = Math.min(1f, (float) age / lifetime);
        float[] ac = part.alphaCurve;
        return ac == null ? 1f : u < ac[0] ? u / ac[0] : u < ac[0] + ac[1] ? 1f : Math.max(0f, 1f - (u - ac[0] - ac[1]) / ac[2]);
    }

    static float size(FxClient.Part part, float base, float age, int lifetime) {
        if (part.sizeCurve == null) return base;
        float u = Math.min(1f, age / lifetime);
        return base * (part.sizeCurve[0] + (part.sizeCurve[1] - part.sizeCurve[0]) * u);
    }

    private void frame() {
        var s = part.sprites();
        this.setSprite(s[sprite(part, s.length, this.age, this.lifetime, pick)]);
        this.alpha = alpha(part, this.age, this.lifetime);
    }

    @Override
    public float getQuadSize(float pt) {
        return size(part, baseSize, this.age + pt, this.lifetime);
    }

    @Override
    protected int getLightColor(float pt) {
        return part.fullBright ? 0xF000F0 : super.getLightColor(pt);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return part.blend == 0 ? GlowParticleRenderType.INSTANCE : part.blend == 1 ? ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT : ParticleRenderType.PARTICLE_SHEET_OPAQUE;
    }

    @Override
    public void remove() {
        if (!this.removed) {
            LIVE--;
            if (owner != null) owner.live--;
        }
        super.remove();
    }
}
