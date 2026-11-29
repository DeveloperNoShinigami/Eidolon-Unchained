package com.bluelotuscoding.eidolonunchained.client;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.AvatarParticles;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import elucent.eidolon.client.particle.Particles;
import elucent.eidolon.registries.EidolonParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.event.GeoRenderEvent;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.io.Reader;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Spawns the particles scripts declared with {@code EidolonUnchained.avatarParticles(type)} at a GeckoLib entity's
 * animated locators or bone pivots. The point is placed the way GeoEntityRenderer draws it (entity position, render
 * scale, body turn, then each bone's offset, pivot, rotation and scale from the root down); GeckoLib's own tracked
 * world matrix put it far off on EntityJS avatars. Entity types no script names are skipped at once.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID, value = Dist.CLIENT)
public final class AvatarParticlesClient {
    /** A locator: its bone and its model-space point (bedrock space, x mirrored, 1/16 block), as the hexblade reads them. */
    private record Spot(String bone, float x, float y, float z) {
    }

    private static final Map<ResourceLocation, Map<String, Spot>> LOCATORS = new HashMap<>();
    private static final Map<Entity, Long> LAST_TICK = new WeakHashMap<>();
    private static final RandomSource RND = RandomSource.create();
    private static Field scaleWidth, scaleHeight;

    private AvatarParticlesClient() {
    }

    /** The Seer's lantern wisps at night (soft violet), unless a script declares his particles itself. */
    private static final List<AvatarParticles.Emitter> SEER_NIGHT = List.of(new AvatarParticles.Emitter("lantern", "wisp",
            new float[]{0.72f, 0.61f, 1f}, new float[]{0.45f, 0.35f, 0.9f}, 0.35, 0.2f, 30, 0.6f, 0.06, new double[]{0, 0.012, 0}, 0.006, 0));

    private static List<AvatarParticles.Emitter> emitters(Entity e) {
        var scripted = AvatarParticles.BY_ENTITY.isEmpty() ? null : AvatarParticles.BY_ENTITY.get(ForgeRegistries.ENTITY_TYPES.getKey(e.getType()));
        if (scripted == null && e instanceof com.bluelotuscoding.eidolonunchained.seer.SeerEntity)
            return com.bluelotuscoding.eidolonunchained.seer.SeerEntity.isNight(e.level()) ? SEER_NIGHT : null;
        return scripted;
    }

    @SubscribeEvent
    public static void post(GeoRenderEvent.Entity.Post event) {
        Entity entity = event.getEntity();
        var list = emitters(entity);
        if (list == null || Minecraft.getInstance().isPaused()) return;
        long tick = entity.level().getGameTime();
        Long last = LAST_TICK.put(entity, tick);
        if (last != null && last == tick) return; // once per game tick, however many frames are drawn
        var spots = locators(event);
        Matrix4f root = rootMatrix(event, entity);
        for (var em : list) {
            var bone = bone(event.getModel(), spots, em.where());
            if (bone.isEmpty()) continue;
            int n = (int) em.rate() + (RND.nextDouble() < em.rate() % 1 ? 1 : 0);
            if (n == 0) continue;
            GeoBone b = bone.get();
            Matrix4f m = boneMatrix(root, b);
            Spot s = spots.get(em.where());
            for (int i = 0; i < n; i++) {
                float x = s != null ? s.x() : b.getPivotX() / 16f, y = s != null ? s.y() : b.getPivotY() / 16f, z = s != null ? s.z() : b.getPivotZ() / 16f;
                if (em.ring() > 0) {
                    double a = RND.nextDouble() * Math.PI * 2;
                    x += (float) (Math.cos(a) * em.ring() / 16);
                    y += (float) (Math.sin(a) * em.ring() / 16);
                }
                Vector4f w = m.transform(new Vector4f(x, y, z, 1f));
                spawn(entity, em, w.x(), w.y(), w.z());
            }
        }
    }

    /** GeoEntityRenderer's model root: position, render scale (preRender), body turn (applyRotations), the 0.01 lift. */
    private static Matrix4f rootMatrix(GeoRenderEvent.Entity.Post event, Entity entity) {
        float pt = event.getPartialTick(), sw = 1, sh = 1;
        try {
            if (scaleWidth == null) {
                Field w = GeoEntityRenderer.class.getDeclaredField("scaleWidth"), h = GeoEntityRenderer.class.getDeclaredField("scaleHeight");
                w.setAccessible(true);
                h.setAccessible(true);
                scaleHeight = h;
                scaleWidth = w;
            }
            GeoEntityRenderer<?> r = event.getRenderer();
            sw = scaleWidth.getFloat(r);
            sh = scaleHeight.getFloat(r);
        } catch (ReflectiveOperationException ignored) {
        }
        float yaw = entity instanceof LivingEntity l ? Mth.rotLerp(pt, l.yBodyRotO, l.yBodyRot) : entity.getViewYRot(pt);
        Vec3 pos = entity.getPosition(pt);
        return new Matrix4f().translation((float) pos.x, (float) pos.y, (float) pos.z).scale(sw, sh, sw)
                .rotateY((float) Math.toRadians(180f - yaw)).translate(0, 0.01f, 0);
    }

    /** RenderUtils.prepMatrixForBone for each bone from the root down to this one. */
    private static Matrix4f boneMatrix(Matrix4f root, GeoBone bone) {
        java.util.ArrayDeque<GeoBone> chain = new java.util.ArrayDeque<>();
        for (GeoBone b = bone; b != null; b = b.getParent()) chain.push(b);
        Matrix4f m = new Matrix4f(root);
        for (GeoBone b : chain) {
            m.translate(-b.getPosX() / 16f, b.getPosY() / 16f, b.getPosZ() / 16f)
                    .translate(b.getPivotX() / 16f, b.getPivotY() / 16f, b.getPivotZ() / 16f)
                    .rotateZ(b.getRotZ()).rotateY(b.getRotY()).rotateX(b.getRotX())
                    .scale(b.getScaleX(), b.getScaleY(), b.getScaleZ())
                    .translate(-b.getPivotX() / 16f, -b.getPivotY() / 16f, -b.getPivotZ() / 16f);
        }
        return m;
    }

    private static void spawn(Entity entity, AvatarParticles.Emitter em, double x, double y, double z) {
        RegistryObject<?> type = switch (em.particle()) {
            case "flame" -> EidolonParticles.FLAME_PARTICLE;
            case "sparkle" -> EidolonParticles.SPARKLE_PARTICLE;
            case "smoke" -> EidolonParticles.SMOKE_PARTICLE;
            case "bubble" -> EidolonParticles.BUBBLE_PARTICLE;
            default -> EidolonParticles.WISP_PARTICLE;
        };
        float[] c = em.color(), c2 = em.color2();
        double[] v = em.velocity();
        Particles.create(type).setColor(c[0], c[1], c[2], c2[0], c2[1], c2[2]).setAlpha(em.alpha(), 0f).setScale(em.scale(), 0f)
                .setLifetime(em.life()).disableGravity().randomOffset(em.spread()).randomVelocity(em.drift())
                .addVelocity(v[0], v[1], v[2]).spawn(entity.level(), x, y, z);
    }

    /** The bone that owns a locator, or the bone of that name. */
    private static java.util.Optional<GeoBone> bone(BakedGeoModel model, Map<String, Spot> spots, String where) {
        Spot s = spots.get(where);
        return model.getBone(s != null ? s.bone() : where);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Map<String, Spot> locators(GeoRenderEvent.Entity event) {
        ResourceLocation geo = ((software.bernie.geckolib.model.GeoModel) event.getRenderer().getGeoModel()).getModelResource((software.bernie.geckolib.core.animatable.GeoAnimatable) event.getEntity());
        return LOCATORS.computeIfAbsent(geo, AvatarParticlesClient::read);
    }

    /** GeckoLib does not keep locators, so read them from the geo file. */
    private static Map<String, Spot> read(ResourceLocation geo) {
        Map<String, Spot> out = new HashMap<>();
        var res = Minecraft.getInstance().getResourceManager().getResource(geo);
        if (res.isEmpty()) return out;
        try (Reader reader = res.get().openAsReader()) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (var boneEl : root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
                JsonObject bone = boneEl.getAsJsonObject();
                if (!bone.has("locators")) continue;
                for (var e : bone.getAsJsonObject("locators").entrySet()) {
                    var v = e.getValue().isJsonArray() ? e.getValue().getAsJsonArray() : e.getValue().getAsJsonObject().getAsJsonArray("offset");
                    out.put(e.getKey(), new Spot(bone.get("name").getAsString(), -v.get(0).getAsFloat() / 16f, v.get(1).getAsFloat() / 16f, v.get(2).getAsFloat() / 16f));
                }
            }
        } catch (Exception e) {
            EidolonUnchained.LOGGER.warn("avatar particles: could not read locators from {}: {}", geo, e.toString());
        }
        return out;
    }
}
