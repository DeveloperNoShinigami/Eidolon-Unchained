package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.casting.PlayerChantState;
import com.bluelotuscoding.eidolonunchained.network.ChantInputPacket;
import com.bluelotuscoding.eidolonunchained.network.ChantStatePacket;
import com.bluelotuscoding.eidolonunchained.network.EUNetwork;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Client side of active chanting (D37): sign slot keys (1–9) and a cancel key; no cast key and no HUD ribbon. The
 * signs appear in the world as they are chanted (server particles) and the chant fires when it matches. Defaults per
 * D34: slots 1–4 on G/H/J/K, cancel X; everything rebindable.
 */
public final class ChantClient {
    public static final String CATEGORY = "key.categories.eidolonunchained";
    public static final KeyMapping[] SLOT_KEYS = new KeyMapping[PlayerChantState.SLOTS];
    public static final KeyMapping CLEAR = key("clear", GLFW.GLFW_KEY_X);

    // last synced state (for client scripts and future presentation)
    public static List<String> signs = new ArrayList<>();
    public static String spell = "";
    public static int cost = 0;
    public static List<String> slots = new ArrayList<>();

    private static final int[] SLOT_DEFAULTS = {GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_K,
            InputConstants.UNKNOWN.getValue(), InputConstants.UNKNOWN.getValue(), InputConstants.UNKNOWN.getValue(),
            InputConstants.UNKNOWN.getValue(), InputConstants.UNKNOWN.getValue()};

    static {
        for (int i = 0; i < SLOT_KEYS.length; i++) SLOT_KEYS[i] = key("slot_" + (i + 1), SLOT_DEFAULTS[i]);
    }

    private ChantClient() {
    }

    private static KeyMapping key(String name, int defaultKey) {
        return new KeyMapping("key." + EidolonUnchained.MOD_ID + "." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, defaultKey, CATEGORY);
    }

    /**
     * The chant rings one view shows, by caster id: the world's ({@link #WORLD}, fed by the synced chant state) or a codex
     * page's own (fed by the same syncs from {@link com.bluelotuscoding.eidolonunchained.fx.ChantTimeline}).
     */
    public static final class Rings {
        /** Signs currently shown around a caster: what the ring renderer draws. */
        public final java.util.Map<Integer, List<String>> rings = new java.util.HashMap<>();
        public final java.util.Set<Integer> winding = new java.util.HashSet<>();
        public final java.util.Map<Integer, Ball> balls = new java.util.HashMap<>();
        public final java.util.Map<Integer, Ending> endings = new java.util.HashMap<>();

        /**
         * One chant state for {@code id}: an empty list ends the ring ({@code winding} then means the chant went off,
         * {@code anim} = its cast animation); {@code now} is this view's tick, {@code feet} and {@code yaw} the caster's
         * (null feet: the caster is not loaded).
         */
        public void set(int id, List<String> ringSigns, boolean isWinding, String fx, String anim, long now,
                        @org.jetbrains.annotations.Nullable net.minecraft.world.phys.Vec3 feet, float yaw) {
            if (ringSigns.isEmpty()) {
                var old = rings.remove(id);
                var ball = balls.remove(id);
                winding.remove(id);
                if (old == null) return;
                var data = ball == null ? null : ball.data();
                if (isWinding && data != null && feet != null) {
                    // the dip point: where the cast's effect starts (the server plays it at the feet along the flat aim)
                    double r = Math.toRadians(yaw);
                    var dip = feet.add(-Math.sin(r) * data.dip(), 0, Math.cos(r) * data.dip());
                    int release = com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.release(anim);
                    int flight = com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.flight(data);
                    endings.put(id, new Ending(old, true, now, ball, dip, release, flight, new double[3]));
                    if (BALL_LOG && this == WORLD) EidolonUnchained.LOGGER.info("[chant ball] entity {} cast at game tick {}: {} signs collapse over {} ticks, release at +{} ({}), dip at +{}, {} blocks ahead",
                            id, now, old.size(), data.collapse(), release, anim, release + flight, data.dip());
                } else endings.put(id, new Ending(old, isWinding, now, null, null, 0, 0, null));
            } else {
                endings.remove(id);
                rings.put(id, ringSigns);
                if (isWinding) winding.add(id); else winding.remove(id);
                if (fx.isEmpty()) balls.remove(id);
                else {
                    var b = balls.get(id);
                    if (b == null || b.signs() != ringSigns.size() || !b.fx().equals(fx)) balls.put(id, new Ball(fx, ringSigns.size(), now));
                }
            }
        }

        public void clear() {
            rings.clear();
            winding.clear();
            balls.clear();
            endings.clear();
        }
    }

    public static final Rings WORLD = new Rings();
    public static final java.util.Map<Integer, List<String>> RINGS = WORLD.rings;
    public static final java.util.Set<Integer> WINDING = WORLD.winding;

    public static void accept(ChantStatePacket p) {
        var me = Minecraft.getInstance().player;
        if (me != null && me.getId() == p.entityId()) {
            signs = p.signs();
            spell = p.spell();
            cost = p.cost();
            slots = p.slots();
        }
        setRing(p.entityId(), p.signs(), p.winding(), p.fx(), p.anim(), p.tick());
        if (PLAYER_ANIMATOR) ChantPlayerAnimations.play(p.entityId(), p.anim(), p.winding() && p.signs().isEmpty());
    }

    /** Player Animator is installed: chants play their body animations (ChantPlayerAnimations, the only class using it). */
    public static final boolean PLAYER_ANIMATOR = net.minecraftforge.fml.ModList.get().isLoaded("playeranimator");

    public static void acceptMob(com.bluelotuscoding.eidolonunchained.network.MobChantStatePacket p) {
        setRing(p.entityId(), p.signs(), p.cast(), "", "", Long.MAX_VALUE);
    }

    /**
     * The client game tick a packet stamped with server tick {@code stamp} belongs to: the stamp, so the ring and the
     * effects a cast starts on one server tick start on one client tick however late they arrive, never later than now.
     */
    public static long stamped(long stamp) {
        var level = Minecraft.getInstance().level;
        return level == null ? stamp : Math.min(stamp, level.getGameTime());
    }

    /**
     * A ring that just ended, shown for {@link #ENDING_TICKS} like Eidolon's chanter: failing outward if not cast. A cast
     * with a ball (castFx) collapses its signs into the ball, which leaves on the cast animation's release tick and lands
     * {@code flight} ticks later on {@code dip} (world); {@code launch} is where it left from (world), filled when it leaves.
     */
    public record Ending(List<String> signs, boolean cast, long start, @org.jetbrains.annotations.Nullable Ball ball,
                         @org.jetbrains.annotations.Nullable net.minecraft.world.phys.Vec3 dip, int release, int flight, double[] launch) {
        public int ticks() {
            return ball != null ? release + flight + 1 : cast ? com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.COLLAPSE_PLAIN : ENDING_TICKS;
        }
    }

    /** The chant ball shown with a caster's ring: its effect (castFx), the signs in, and when the last one went in (game time). */
    public record Ball(String fx, int signs, long since) {
        public @org.jetbrains.annotations.Nullable com.bluelotuscoding.eidolonunchained.fx.FxBall data() {
            return com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.ball(fx);
        }
    }

    public static final java.util.Map<Integer, Ball> BALLS = WORLD.balls;

    /** Log each cast's ball timing (one line per cast). */
    public static boolean BALL_LOG = true;

    public static final int ENDING_TICKS = 20;
    public static final java.util.Map<Integer, Ending> ENDINGS = WORLD.endings;

    private static void setRing(int entityId, List<String> ringSigns, boolean winding, String fx, String anim, long stamp) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var caster = level.getEntity(entityId) instanceof net.minecraft.world.entity.LivingEntity e ? e : null;
        WORLD.set(entityId, ringSigns, winding, fx, anim, stamped(stamp),caster == null ? null : caster.position(), caster == null ? 0 : caster.getYRot());
    }

    @Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        private ModBus() {
        }

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            for (var k : SLOT_KEYS) event.register(k);
            event.register(CLEAR);
        }

        @SubscribeEvent
        public static void onClientSetup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event) {
            if (PLAYER_ANIMATOR) event.enqueueWork(ChantPlayerAnimations::init);
        }
    }

    @Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
    public static final class ForgeBus {
        private ForgeBus() {
        }

        @SubscribeEvent
        public static void onLoggingOut(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            WORLD.clear();
            if (PLAYER_ANIMATOR) ChantPlayerAnimations.clear();
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null || Minecraft.getInstance().screen != null) return;
            for (int i = 0; i < SLOT_KEYS.length; i++) {
                while (SLOT_KEYS[i].consumeClick()) EUNetwork.sendToServer(ChantInputPacket.sign(i));
            }
            while (CLEAR.consumeClick()) EUNetwork.sendToServer(ChantInputPacket.clear());
        }
    }
}
