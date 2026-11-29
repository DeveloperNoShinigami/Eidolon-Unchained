package com.bluelotuscoding.eidolonunchained.seer;

import com.bluelotuscoding.eidolonunchained.EUConfig;
import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.dialogue.Dialogue;
import com.bluelotuscoding.eidolonunchained.entity.EUEntities;
import com.bluelotuscoding.eidolonunchained.network.CallingPacket;
import com.bluelotuscoding.eidolonunchained.network.EUNetwork;
import com.bluelotuscoding.eidolonunchained.patron.Callings;
import com.bluelotuscoding.eidolonunchained.task.Tasks;
import elucent.eidolon.util.EntityUtil;
import elucent.eidolon.util.KnowledgeUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * The Seer at runtime (Wave D, steps 11-12, D60/D67): his scripted trades and prophecy pool, his yes/no question in
 * chat, village visits and chance appearances, the monster-free circle around him, what he senses within
 * {@code seer.detectRadius}, and the hooks the KubeJS layer turns into {@code prophecyAccepted}, {@code prophecyCompleted}
 * and {@code seerSensed}. One conversation per player at a time: a calling, a prayer, a talk or his question.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class Seers {
    public static final int COLOR = 0xB79CFF;
    public static final ResourceLocation VOICE = new ResourceLocation("eidolon", "chant_word");
    /** How long he stays on a village visit, and after a chance appearance (ticks), unless a prophecy keeps him. */
    public static final int VISIT_TICKS = 24000, APPEARANCE_TICKS = 6000;
    private static final int TYPING_GRACE_TICKS = 120, ANSWER_TICKS = 60 * 20;

    public record Trade(ItemStack cost, ItemStack cost2, ItemStack result, int uses) {
    }

    public interface Hook {
        void run(ServerPlayer player, @Nullable SeerEntity seer, ResourceLocation id);
    }

    /** Set by the KubeJS layer: prophecyAccepted, prophecyCompleted (id = the prophecy), seerSensed (id = the discovery). */
    public static Hook onAccepted = (p, s, id) -> { }, onCompleted = (p, s, id) -> { }, onSensed = (p, s, id) -> { };

    static final List<Trade> TRADES = new ArrayList<>();
    /** Seers in loaded server levels. */
    static final Set<SeerEntity> LOADED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private record Ask(UUID seer, ResourceLocation prophecy, boolean giveUp, long expiresAt) {
    }

    private static final Map<UUID, Ask> ASKING = new HashMap<>();

    private Seers() {
    }

    // ---- declarations (EidolonUnchainedEvents.seer, server start and /reload) ----

    public static void beginScripted() {
        TRADES.clear();
    }

    public static Prophecy prophecy(ResourceLocation id) {
        return Tasks.declare(new Prophecy(id));
    }

    public static void trade(ItemStack cost, ItemStack cost2, ItemStack result, int uses) {
        if (cost.isEmpty() || result.isEmpty()) throw new IllegalArgumentException("Eidolon Unchained: seer trade needs a cost and a result");
        if (uses < 1) throw new IllegalArgumentException("Eidolon Unchained: seer trade uses must be >= 1");
        TRADES.add(new Trade(cost.copy(), cost2.copy(), result.copy(), uses));
    }

    public static @Nullable Prophecy find(ResourceLocation id) {
        return Tasks.find(id) instanceof Prophecy p ? p : null;
    }

    public static boolean isAsking(Player player) {
        return ASKING.containsKey(player.getUUID());
    }

    // ---- talking to him ----

    /** A right-click on the Seer (server, main hand): true when he spoke and the trade screen must stay shut. */
    public static boolean interact(SeerEntity seer, ServerPlayer player) {
        if (player instanceof FakePlayer || player.isShiftKeyDown()) return false;       // sneaking: straight to his trades
        if (isAsking(player)) { player.displayClientMessage(Component.translatable("eidolonunchained.calling.unclear"), false); return true; }
        if (Dialogue.inConversation(player)) return false;
        seer.getLookControl().setLookAt(player);
        if (reissueLetters(player)) { speakAsSeer(player, seer, List.of("eidolonunchained.seer.letter_again"), false); return true; }
        var held = player.getMainHandItem();
        var letter = SealedLetterItem.prophecyOf(held);
        if (letter != null && player.getUUID().equals(SealedLetterItem.owner(held)) && Tasks.isActive(player, letter) && !Tasks.isDone(player, letter)) {
            ask(seer, player, letter, true, List.of("eidolonunchained.seer.give_up"));
            return true;
        }
        var p = pick(seer, player);
        if (p != null) {
            seer.triggerAnim("main", "foresee");
            ask(seer, player, p.id, false, p.offer);
            return true;
        }
        if (!seer.getOffers().isEmpty()) return false;
        speakAsSeer(player, seer, List.of("eidolonunchained.seer.nothing"), false);
        return true;
    }

    /**
     * A player whose letter is gone (lost, stolen, in the void, cleared) gets a fresh one with the current progress; the
     * first copy opened fulfils the prophecy and the others turn into empty envelopes. True when one was given.
     */
    static boolean reissueLetters(ServerPlayer player) {
        boolean gave = false;
        for (var id : Tasks.activeIds(player)) {
            var p = find(id);
            if (p == null || SealedLetterItem.has(player, id)) continue;
            var letter = SealedLetterItem.create(player, p);
            if (!player.getInventory().add(letter)) player.drop(letter, false);
            gave = true;
        }
        return gave;
    }

    private static void ask(SeerEntity seer, ServerPlayer player, ResourceLocation prophecy, boolean giveUp, List<String> lines) {
        ASKING.put(player.getUUID(), new Ask(seer.getUUID(), prophecy, giveUp, player.level().getGameTime() + TYPING_GRACE_TICKS + ANSWER_TICKS));
        speakAsSeer(player, seer, lines, true);
    }

    /** The prophecies he can offer this player now, weighted. */
    public static List<Prophecy> offerable(SeerEntity seer, ServerPlayer player) {
        var out = new ArrayList<Prophecy>();
        long now = player.level().getGameTime();
        var ctx = new EventContext("seer").player(player).entity(seer).at(player.level(), player.blockPosition());
        var all = Tasks.all();
        outer:
        for (var t : all) {
            if (!(t instanceof Prophecy p)) continue;
            if (Tasks.isActive(player, p.id) || Tasks.isLost(player, p.id)) continue;
            if (p.once && Tasks.completed(player, p.id) > 0) continue;
            if (Tasks.cooldownUntil(player, p.id) > now) continue;
            boolean chained = false, unlocked = false;                 // a .then target waits for one of the prophecies before it
            for (var q : all) {
                if (!(q instanceof Prophecy before) || !p.id.equals(before.then)) continue;
                chained = true;
                if (Tasks.completed(player, before.id) > 0 && (before.research == null || KnowledgeUtil.knowsResearch(player, before.research))) unlocked = true;
            }
            if (chained && !unlocked) continue;
            for (var c : p.offeredIf) if (!c.matches(ctx)) continue outer;
            if (p.near != null && !senses(seer, p.near[0], p.near[1])) continue;
            out.add(p);
        }
        return out;
    }

    private static @Nullable Prophecy pick(SeerEntity seer, ServerPlayer player) {
        var list = offerable(seer, player);
        int total = 0;
        for (var p : list) total += p.weight;
        if (total == 0) return null;
        int roll = seer.getRandom().nextInt(total);
        for (var p : list) if ((roll -= p.weight) < 0) return p;
        return list.get(0);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onChat(ServerChatEvent event) {
        var player = event.getPlayer();
        var ask = ASKING.get(player.getUUID());
        if (ask == null) return;
        event.setCanceled(true);                                      // private, as a calling's answer
        player.sendSystemMessage(Component.translatable("eidolonunchained.calling.you", event.getRawText()).withStyle(s -> s.withColor(0xAAAAAA)));
        var answer = Callings.normalize(event.getRawText());
        boolean yes = Callings.matches(answer, Callings.Settings.DEFAULT.yes()), no = Callings.matches(answer, Callings.Settings.DEFAULT.no());
        if (!yes && !no) { player.displayClientMessage(Component.translatable("eidolonunchained.calling.unclear"), false); return; }
        ASKING.remove(player.getUUID());
        var seer = player.serverLevel().getEntity(ask.seer) instanceof SeerEntity s ? s : null;
        var p = find(ask.prophecy);
        if (ask.giveUp) {
            if (!yes) { speakAsSeer(player, seer, List.of("eidolonunchained.seer.keep"), false); return; }
            giveUp(player, ask.prophecy, p == null ? 1200 * 20 : p.cooldownTicks);
            speakAsSeer(player, seer, List.of("eidolonunchained.seer.given_up"), false);
            return;
        }
        if (!yes || p == null) {
            Tasks.cooldown(player, ask.prophecy, player.level().getGameTime() + (p == null ? 0 : p.cooldownTicks));
            speakAsSeer(player, seer, List.of("eidolonunchained.seer.decline"), false);
            return;
        }
        accept(player, seer, p);
        speakAsSeer(player, seer, List.of("eidolonunchained.seer.accept"), false);
    }

    /** Yes: the sealed letter, tied to the player; he stays until it is fulfilled. */
    public static void accept(ServerPlayer player, @Nullable SeerEntity seer, Prophecy p) {
        Tasks.start(player, p, seer == null ? null : seer.getUUID());
        if (seer != null) seer.addPending(player.getUUID(), p.id);
        var letter = SealedLetterItem.create(player, p);
        if (!player.getInventory().add(letter)) player.drop(letter, false);
        onAccepted.run(player, seer, p.id);
    }

    /** Given up at the Seer: gone from the player's letters, on its cooldown before he offers it again. */
    static void giveUp(ServerPlayer player, ResourceLocation id, long cooldownTicks) {
        release(player, id);
        Tasks.drop(player, id);
        Tasks.cooldown(player, id, player.level().getGameTime() + cooldownTicks);
        SealedLetterItem.removeAll(player, id);
    }

    /** It no longer keeps any Seer from leaving (fulfilled, given up or burnt). */
    public static void release(Player player, ResourceLocation id) {
        for (var s : List.copyOf(LOADED)) s.removePending(player.getUUID(), id);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        if (!ASKING.isEmpty() && server.getTickCount() % 20 == 0) {
            long now = server.overworld().getGameTime();
            for (var it = ASKING.entrySet().iterator(); it.hasNext(); ) {
                var e = it.next();
                if (e.getValue().expiresAt > now) continue;
                it.remove();
                var player = server.getPlayerList().getPlayer(e.getKey());
                if (player == null) continue;
                var ask = e.getValue();
                var seer = player.serverLevel().getEntity(ask.seer) instanceof SeerEntity s ? s : null;
                if (ask.giveUp) { speakAsSeer(player, seer, List.of(), false); continue; }   // clears the hint
                var p = find(ask.prophecy);
                Tasks.cooldown(player, ask.prophecy, now + (p == null ? 0 : p.cooldownTicks));
                speakAsSeer(player, seer, List.of("eidolonunchained.seer.silence"), false);
            }
        }
        if (server.getTickCount() % 1200 == 600) visitVillages(server.overworld());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ASKING.remove(event.getEntity().getUUID());
    }

    /** {@code /eu discoveries reset}: a pending question. */
    public static void forget(ServerPlayer player) {
        if (ASKING.remove(player.getUUID()) != null) speakAsSeer(player, null, List.of(), false);
    }

    /**
     * His voice: typed on the action bar (callings' client) and kept in chat. No lines: clears an open question. While
     * the player is in another conversation (a god's calling, a prayer, a talk) a remark goes to chat only, so the
     * action bar keeps the god's question.
     */
    public static void speakAsSeer(ServerPlayer player, @Nullable SeerEntity seer, List<String> lines, boolean awaitAnswer) {
        if (player instanceof FakePlayer) return;
        Component name = seer != null ? seer.getDisplayName() : Component.translatable("entity." + EidolonUnchained.MOD_ID + ".seer");
        List<Component> said = lines.stream().map(l -> (Component) Component.translatableWithFallback(l, l, player.getDisplayName())).toList();
        if (awaitAnswer || !Dialogue.inConversation(player)) EUNetwork.sendTo(player, new CallingPacket(name, COLOR, VOICE, said, awaitAnswer));
        for (var line : said)
            player.sendSystemMessage(Component.empty().append(name.copy().withStyle(s -> s.withColor(COLOR).withBold(true)))
                    .append(Component.literal(": ").withStyle(s -> s.withColor(COLOR))).append(line.copy().withStyle(s -> s.withColor(COLOR))));
    }

    // ---- what he senses (seer.detectRadius) ----

    /** A discovery fired for a player: the nearest Seer within the radius of where it happened senses it. */
    public static void onDiscovery(Discovery discovery, ServerPlayer player, EventContext ctx) {
        if (LOADED.isEmpty()) return;
        var level = ctx.getLevel() != null ? ctx.getLevel() : player.level();
        var at = Vec3.atCenterOf(ctx.getPos() != null ? ctx.getPos() : player.blockPosition());
        var seer = nearest(level, at, EUConfig.SEER_DETECT_RADIUS.get());
        if (seer == null) return;
        try {
            onSensed.run(player, seer, discovery.id());
        } catch (RuntimeException e) {
            EidolonUnchained.LOGGER.error("seerSensed script for {} threw: {}", discovery.id(), e.toString());
        }
        if (discovery.seerLine() != null) speakAsSeer(player, seer, List.of(discovery.seerLine()), false);
    }

    /** Is a structure, block or biome (id or #tag) within seer.detectRadius of him? Only loaded chunks are looked at. */
    public static boolean senses(SeerEntity seer, String kind, String idOrTag) {
        if (!(seer.level() instanceof ServerLevel level)) return false;
        int r = EUConfig.SEER_DETECT_RADIUS.get();
        var center = seer.blockPosition();
        boolean tag = idOrTag.startsWith("#");
        var rl = new ResourceLocation(tag ? idOrTag.substring(1) : idOrTag);
        int minCx = (center.getX() - r) >> 4, maxCx = (center.getX() + r) >> 4, minCz = (center.getZ() - r) >> 4, maxCz = (center.getZ() + r) >> 4;
        switch (kind) {
            case "structure" -> {
                var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
                var key = TagKey.create(Registries.STRUCTURE, rl);
                for (int cx = minCx; cx <= maxCx; cx++) for (int cz = minCz; cz <= maxCz; cz++) {
                    if (!level.hasChunk(cx, cz)) continue;
                    var chunk = level.getChunk(cx, cz);
                    var found = new java.util.HashSet<>(chunk.getAllReferences().keySet());
                    found.addAll(chunk.getAllStarts().keySet());
                    for (var s : found) {
                        var holder = registry.wrapAsHolder(s);
                        if (tag ? holder.is(key) : holder.is(rl)) return true;
                    }
                }
                return false;
            }
            case "block" -> {
                var key = TagKey.create(Registries.BLOCK, rl);
                var block = tag ? null : net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(rl);
                java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> is = tag ? s -> s.is(key) : s -> s.is(block);
                long r2 = (long) r * r;
                var p = new BlockPos.MutableBlockPos();
                for (int cx = minCx; cx <= maxCx; cx++) for (int cz = minCz; cz <= maxCz; cz++) {
                    if (!level.hasChunk(cx, cz)) continue;
                    var chunk = level.getChunk(cx, cz);
                    var sections = chunk.getSections();
                    for (int i = 0; i < sections.length; i++) {
                        var section = sections[i];
                        int baseY = level.getSectionYFromSectionIndex(i) << 4;
                        if (section.hasOnlyAir() || baseY + 15 < center.getY() - r || baseY > center.getY() + r || !section.getStates().maybeHas(is)) continue;
                        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                            if (!is.test(section.getBlockState(x, y, z))) continue;
                            p.set((cx << 4) + x, baseY + y, (cz << 4) + z);
                            if (p.distSqr(center) <= r2) return true;
                        }
                    }
                }
                return false;
            }
            case "biome" -> {
                var key = TagKey.create(Registries.BIOME, rl);
                for (int dx = -r; dx <= r; dx += 8) for (int dz = -r; dz <= r; dz += 8) {
                    if (dx * dx + dz * dz > r * r) continue;
                    var p = center.offset(dx, 0, dz);
                    if (!level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) continue;
                    Holder<net.minecraft.world.level.biome.Biome> b = level.getBiome(p);
                    if (tag ? b.is(key) : b.is(rl)) return true;
                }
                return false;
            }
            default -> throw new IllegalArgumentException("Eidolon Unchained: unknown near kind '" + kind + "'");
        }
    }

    static @Nullable SeerEntity nearest(Level level, Vec3 at, double radius) {
        SeerEntity best = null;
        double bestD = radius * radius;
        for (var s : LOADED) {
            if (s.level() != level || !s.isAlive()) continue;
            double d = s.distanceToSqr(at);
            if (d <= bestD) { bestD = d; best = s; }
        }
        return best;
    }

    // ---- presence: no monster near him attacks or spawns ----

    /** A monster his circle keeps off: not a thrall, not a boss (forge:bosses; a Wither must stay a Wither). */
    static boolean exempt(LivingEntity e) {
        return EntityUtil.isEnthralled(e) || com.bluelotuscoding.eidolonunchained.thrall.Thralls.isBoss(e);
    }

    static boolean repelled(LivingEntity e) {
        if (LOADED.isEmpty() || !(e instanceof Enemy) || e.level().isClientSide || exempt(e)) return false;
        return nearest(e.level(), e.position(), EUConfig.SEER_REPEL_RADIUS.get()) != null;
    }

    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewTarget() != null && repelled(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker && repelled(attacker)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onSpawn(MobSpawnEvent.FinalizeSpawn event) {
        if (!(event.getLevel() instanceof ServerLevel)) return;      // worldgen (a WorldGenRegion, off the server thread)
        var type = event.getSpawnType();
        boolean natural = type == MobSpawnType.NATURAL || type == MobSpawnType.CHUNK_GENERATION || type == MobSpawnType.SPAWNER
                || type == MobSpawnType.STRUCTURE || type == MobSpawnType.PATROL || type == MobSpawnType.REINFORCEMENT;
        if (natural && repelledAt(event.getEntity(), event.getX(), event.getY(), event.getZ())) event.setSpawnCancelled(true);
    }

    private static boolean repelledAt(Mob mob, double x, double y, double z) {
        if (LOADED.isEmpty() || !(mob instanceof Enemy)) return false;
        return nearest(mob.level(), new Vec3(x, y, z), EUConfig.SEER_REPEL_RADIUS.get()) != null;
    }

    /** Each second: monsters within the radius lose their target and are driven outward. */
    public static void driveOut(SeerEntity seer) {
        int r = EUConfig.SEER_REPEL_RADIUS.get();
        if (r <= 0) return;
        for (var mob : seer.level().getEntitiesOfClass(Mob.class, seer.getBoundingBox().inflate(r), m -> m instanceof Enemy && m.isAlive() && !exempt(m))) {
            var away = mob.position().subtract(seer.position());
            if (away.lengthSqr() > (double) r * r) continue;
            if (mob.getTarget() != null) mob.setTarget(null);
            var dir = new Vec3(away.x, 0, away.z);
            dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : dir.normalize();
            var to = mob.position().add(dir.scale(16));
            mob.getNavigation().moveTo(to.x, to.y, to.z, 1.2);
            mob.setDeltaMovement(mob.getDeltaMovement().add(dir.scale(0.2)));
        }
    }

    // ---- coming and going ----

    /** Once a minute: by config chance, he comes to a village a player is in (none of him within 128 blocks). */
    private static void visitVillages(ServerLevel level) {
        double chance = EUConfig.SEER_VISIT_CHANCE.get();
        if (chance <= 0) return;
        for (var player : level.players()) {
            if (player instanceof FakePlayer || player.isSpectator() || level.getRandom().nextDouble() >= chance) continue;
            if (nearest(level, player.position(), 128) != null) continue;
            var meeting = level.getPoiManager().find(h -> h.is(PoiTypes.MEETING), p -> true, player.blockPosition(), 48, PoiManager.Occupancy.ANY);
            if (meeting.isEmpty()) continue;
            var seer = spawnNear(level, meeting.get(), VISIT_TICKS);
            if (seer != null) EidolonUnchained.LOGGER.info("The Seer visits the village at {}", meeting.get().toShortString());
        }
    }

    /** A chance appearance near the player (discovery .summonSeer, EidolonUnchained.summonSeer); null when one is near already. */
    public static @Nullable SeerEntity summonNear(ServerPlayer player) {
        if (nearest(player.level(), player.position(), EUConfig.SEER_DETECT_RADIUS.get()) != null) return null;
        var seer = spawnNear(player.serverLevel(), player.blockPosition(), APPEARANCE_TICKS);
        if (seer != null) player.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.WITCH, seer.getX(), seer.getY() + 1, seer.getZ(), 30, 0.4, 0.8, 0.4, 0.02);
        return seer;
    }

    /** Spawns him on open ground within 8 blocks of the spot (same floor: caves too); he leaves after stayTicks unless a prophecy keeps him. */
    public static @Nullable SeerEntity spawnNear(ServerLevel level, BlockPos center, int stayTicks) {
        var type = EUEntities.SEER.get();
        var rnd = level.getRandom();
        for (int i = 0; i < 16; i++) {
            int x = center.getX() + rnd.nextInt(17) - 8, z = center.getZ() + rnd.nextInt(17) - 8;
            BlockPos pos = null;
            for (int y = center.getY() + 4; y >= center.getY() - 6 && pos == null; y--) {
                var at = new BlockPos(x, y, z);
                if (level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)
                        && level.noCollision(type.getAABB(x + 0.5, y, z + 0.5)) && level.getFluidState(at).isEmpty()) pos = at;
            }
            if (pos == null) continue;
            int y = pos.getY();
            var seer = type.create(level);
            if (seer == null) return null;
            seer.moveTo(x + 0.5, y, z + 0.5, rnd.nextFloat() * 360, 0);
            seer.setDespawnDelay(stayTicks);
            level.addFreshEntity(seer);
            return seer;
        }
        return null;
    }
}
