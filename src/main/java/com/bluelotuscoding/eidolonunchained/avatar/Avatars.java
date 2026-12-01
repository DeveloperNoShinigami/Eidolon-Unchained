package com.bluelotuscoding.eidolonunchained.avatar;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.DeityHooks;
import com.bluelotuscoding.eidolonunchained.network.AvatarCuePacket;
import com.bluelotuscoding.eidolonunchained.network.EUNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Clip cues for a god's avatar entities (EntityJS / GeckoLib; the entity type is the deity's {@code .model(id)}): the
 * clip {@code talk} plays when the god speaks to a player near the avatar, {@code manifest} when the avatar appears in
 * the world. The clips are optional: a model without them plays nothing ({@code client/AvatarCueClient}).
 * Not related to effigies, which have their own presence ({@code effigy/ScriptedEffigyTile}).
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class Avatars {
    /** How far from the player an avatar hears its god speak. */
    public static final int RANGE = 48;
    /** Clients start tracking a new avatar on the tick after it joins, so the manifest cue waits one tick. */
    private static final int MANIFEST_DELAY = 1;
    /** Entity persistent data: set at the first manifest, so a dimension change (a rejoin that is not a load from disk) does not replay it. */
    public static final String MANIFESTED = "eu_manifested";
    private static final Map<Entity, Integer> MANIFESTING = new HashMap<>();

    private Avatars() {
    }

    /** The god's avatar entities within {@link #RANGE} of the player. */
    public static List<Entity> near(ServerPlayer player, ResourceLocation god) {
        var model = DeityHooks.model(god);
        if (model == null) return List.of();
        return player.level().getEntitiesOfClass(Entity.class, new AABB(player.blockPosition()).inflate(RANGE),
                e -> model.equals(ForgeRegistries.ENTITY_TYPES.getKey(e.getType())));
    }

    /** Plays {@code clip} ({@code talk}, {@code manifest}) on the god's avatars near the player, for everyone who sees them. */
    public static void cue(ServerPlayer player, ResourceLocation god, String clip) {
        for (var avatar : new ArrayList<>(near(player, god))) EUNetwork.sendToTracking(avatar, new AvatarCuePacket(avatar.getId(), clip));
    }

    /** True while a freshly spawned avatar waits to manifest. */
    public static boolean isManifesting(Entity avatar) {
        return MANIFESTING.containsKey(avatar);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        // a spawn, not a chunk load: an avatar that was already there does not manifest again
        if (event.getLevel().isClientSide() || event.loadedFromDisk()) return;
        var avatar = event.getEntity();
        if (avatar.getPersistentData().getBoolean(MANIFESTED)) return;
        if (DeityHooks.isAvatar(ForgeRegistries.ENTITY_TYPES.getKey(avatar.getType()))) {
            avatar.getPersistentData().putBoolean(MANIFESTED, true);
            MANIFESTING.put(avatar, MANIFEST_DELAY);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || MANIFESTING.isEmpty()) return;
        for (var it = MANIFESTING.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            int left = e.getValue() - 1;
            if (left > 0) { e.setValue(left); continue; }
            it.remove();
            if (e.getKey().isAlive()) EUNetwork.sendToTracking(e.getKey(), new AvatarCuePacket(e.getKey().getId(), "manifest"));
        }
    }
}
