package com.bluelotuscoding.eidolonunchained.client;

import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Where a drawn hexblade's blade is right now, in world space: the left and right edge lines (one point pair per spine
 * locator, the last pair closing to the tip). The renderer replaces it every time it draws the blade (every frame); the
 * blade's locked fx particles read it every frame, so they sit on the blade wherever it is drawn, with no tick lag.
 * A point is given as {@code t} (0 at the guard, 1 at the tip, by length) and {@code u} (0 on the left edge, 1 on the
 * right; outside 0..1 lies beyond the edges, for an aura).
 */
public final class BladeFrame {
    /** The latest frame of each blade, by its GeckoLib stack id. */
    static final Map<Long, BladeFrame> FRAMES = new HashMap<>();

    final Vec3[] l, r;
    final double[] at;     // cumulative length at each pair, 0..total
    final double total;
    final Vec3 normal;     // the blade's face normal (for depth)
    long tick;             // game tick of the last update
    boolean growing;       // clearly longer than on the previous frame (the clip growing it, not first-person bobbing)
    Vec3 cam = Vec3.ZERO;  // the camera when it was drawn
    org.joml.Quaternionf rot = new org.joml.Quaternionf();   // and its rotation
    boolean hand;          // drawn as the first-person hand (carried with the camera)

    BladeFrame(Vec3[] l, Vec3[] r) {
        this.l = l;
        this.r = r;
        at = new double[l.length];
        double sum = 0;
        for (int k = 1; k < l.length; k++) {
            sum += l[k - 1].add(r[k - 1]).scale(0.5).distanceTo(l[k].add(r[k]).scale(0.5));
            at[k] = sum;
        }
        total = sum;
        Vec3 along = l[l.length - 1].add(r[r.length - 1]).subtract(l[0].add(r[0])), across = r[0].subtract(l[0]);
        Vec3 n = along.cross(across);
        normal = n.lengthSqr() < 1e-12 ? Vec3.ZERO : n.normalize();
    }

    /** Store a blade's new frame, keeping its growth state. */
    static void put(long id, BladeFrame f, long tick) {
        BladeFrame old = FRAMES.put(id, f);
        f.tick = tick;
        f.growing = old != null && f.total > old.total * 1.01;
        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
        f.cam = camera.getPosition();
        f.rot = new org.joml.Quaternionf(camera.rotation());
        if (FRAMES.size() > 64) FRAMES.values().removeIf(x -> tick - x.tick > 40);
    }

    /**
     * Where the point is drawn this frame. A first-person blade is drawn after the particles, so its frame is the last
     * frame's: carry it with the camera (and the hand with it), by how far it moved and turned since, or the particles
     * slide off the blade while the player turns. In other views it was drawn this frame (or is off-screen) and stays put.
     */
    Vec3 drawn(double t, double u, double d, net.minecraft.client.Camera now) {
        if (!hand) return point(t, u, d);
        Vec3 rel = point(t, u, d).subtract(cam);
        var turn = new org.joml.Quaternionf(now.rotation()).mul(new org.joml.Quaternionf(rot).conjugate());
        var v = turn.transform(new org.joml.Vector3f((float) rel.x, (float) rel.y, (float) rel.z));
        return now.getPosition().add(v.x, v.y, v.z);
    }

    /** The point at {@code t} along (by length) and {@code u} across, {@code d} blocks off the blade's face. */
    Vec3 point(double t, double u, double d) {
        double s = Math.max(0, Math.min(1, t)) * total;
        int k = 1;
        while (k < at.length - 1 && at[k] < s) k++;
        double seg = at[k] - at[k - 1], f = seg < 1e-9 ? 0 : (s - at[k - 1]) / seg;
        Vec3 a = l[k - 1].lerp(l[k], f), b = r[k - 1].lerp(r[k], f);
        return a.lerp(b, u).add(normal.scale(d));
    }

    /** The blade's width at {@code t}. */
    double width(double t) {
        return point(t, 0, 0).distanceTo(point(t, 1, 0));
    }
}
