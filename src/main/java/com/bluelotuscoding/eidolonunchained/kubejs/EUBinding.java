package com.bluelotuscoding.eidolonunchained.kubejs;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.CasterBuilder;
import com.bluelotuscoding.eidolonunchained.api.CasterHelper;
import com.bluelotuscoding.eidolonunchained.api.DeityBuilder;
import com.bluelotuscoding.eidolonunchained.api.EUApi;
import com.bluelotuscoding.eidolonunchained.api.EidolonApiValidation;
import com.bluelotuscoding.eidolonunchained.api.PlayerHelper;
import com.bluelotuscoding.eidolonunchained.api.ProjectileBuilder;
import com.bluelotuscoding.eidolonunchained.api.ResearchBuilder;
import com.bluelotuscoding.eidolonunchained.api.RitualBuilder;
import com.bluelotuscoding.eidolonunchained.api.RuneBuilder;
import com.bluelotuscoding.eidolonunchained.api.SignBuilder;
import com.bluelotuscoding.eidolonunchained.api.SoulHelper;
import com.bluelotuscoding.eidolonunchained.api.SpellBuilder;
import com.bluelotuscoding.eidolonunchained.api.codex.CodexApi;
import dev.latvian.mods.kubejs.typings.Info;
import elucent.eidolon.api.deity.Deity;
import elucent.eidolon.api.spells.Rune;
import elucent.eidolon.api.spells.Sign;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

import java.util.List;

/**
 * The {@code EidolonUnchained} global available in every script type. The contract is the script API map
 * (ICM: knowledge/SCRIPT_API.md). Declaring builders are for startup scripts; lookups work anywhere after registration.
 */
public final class EUBinding {
    public static final EUBinding INSTANCE = new EUBinding();

    /** {@code EidolonUnchained.codex.chapter(...)} / {@code .category(...)}: script-authored codex content (D31). */
    public final CodexApi codex = CodexApi.INSTANCE;

    /** {@code EidolonUnchained.tasks}: research task builders (items, xp, kill, biome, structure, dimension, ritual, chant, craft, on). */
    public final ResearchBuilder.Tasks tasks = ResearchBuilder.Tasks.INSTANCE;

    /** {@code EidolonUnchained.conditions}: the Phase 4 condition library (any script type). */
    public final com.bluelotuscoding.eidolonunchained.api.condition.Conditions conditions = com.bluelotuscoding.eidolonunchained.api.condition.Conditions.INSTANCE;

    private EUBinding() {
    }

    // ---- Phase 2 declarations (startup scripts) ----

    @Info("Declare a sign: .sprite('ns:particle/x_sign').color(r, g, b)")
    public SignBuilder sign(String id) {
        return EUApi.sign(id);
    }

    @Info("Declare a rune: .sprite('ns:rune/x').effect(seq => 'pass' | 'fail')")
    public RuneBuilder rune(String id) {
        return EUApi.rune(id);
    }

    @Info("Declare research: .stars(n).foundOn(id).foundBy(trigger, ...conditions).task(step, EidolonUnchained.tasks.kill(...)).random(bool).onResearchComplete(fn)")
    public ResearchBuilder research(String id) {
        return EUApi.research(id);
    }

    @Info("Declare a custom deity: .color(r,g,b).model(id).stage(id, rep, major).requireResearch(id)…")
    public DeityBuilder deity(String id) {
        return EUApi.deity(id);
    }

    @Info("Extend an existing deity (e.g. 'eidolon:light'): stages, requirements, model, reactions")
    public DeityBuilder extendDeity(String id) {
        return EUApi.extendDeity(id);
    }

    @Info("Declare a chant: .cost(n).delay(t).canCast((level,pos,player)=>bool).cast((level,pos,player)=>…).deity(id).minReputation(n); its signs are an eidolon:chant recipe with the same id")
    public SpellBuilder chant(String id) {
        return EUApi.spell(id);
    }

    @Info("Declare an effigy prayer (Eidolon's PrayerSpell): .deity(id).cost(n).reputation(n).power(x).signs(...)")
    public SpellBuilder.Prayer prayer(String id) {
        return EUApi.prayer(id);
    }

    @Info("Declare a ritual: .symbol(rl).color(rgb).require(item, n).requireHealth(n).requireFocus(item).invariant(item).onComplete((level,pos)=>…); a ritual_brazier recipe names it")
    public RitualBuilder ritual(String id) {
        return EUApi.ritual(id);
    }

    @Info("Declare an altar piece for a block id (blocks only; Eidolon has no tag lookup): .light() / .skull() / .plant() / .goblet() / .key(id), .power(n), .capacity(n). Replaces Eidolon's entry for that block if it has one")
    public com.bluelotuscoding.eidolonunchained.api.AltarEntryBuilder altarEntry(String blockId) {
        return EUApi.altarEntry(blockId);
    }

    @Info("Declare an incense for Eidolon's censer: .item(id) required, .duration(ticks).color(r,g,b).range(n).effect(id, amplifier[, ticks]).onTick((level, pos, age) => ...)")
    public com.bluelotuscoding.eidolonunchained.api.IncenseBuilder incense(String id) {
        return EUApi.incense(id);
    }

    @Info("Eidolon particles that follow a GeckoLib entity's animated model (EntityJS avatars included): .emit(locatorOrBone, {particle, color, rate, scale, life, ring, ...})")
    public com.bluelotuscoding.eidolonunchained.api.AvatarParticles avatarParticles(String entityType) {
        return EUApi.avatarParticles(entityType);
    }

    @Info("Declare a three-layer effect made with the minecraft-art skill (startup): .geo(rl).animation(rl).clip(name).alpha(fx.json).texture(rl).glowmask(rl)"
            + ".sequence(rl).anchors(rl).presets(rl).textures(folder).sprites(prefix).damage(rl); play it with playFx")
    public com.bluelotuscoding.eidolonunchained.api.FxEffects.Def fx(String id) {
        return com.bluelotuscoding.eidolonunchained.api.FxEffects.fx(id);
    }

    @Info("Play an effect declared with fx(id) at pos, its +Z (the build's aim) along yaw and pitch; opts: {scale: 1, seed: 0, anchors: {impact: [x, y, z]}, length: blocks} "
            + "(anchors: world positions replacing point anchors; length: stop on hit, see fxRay). On the server it lights the area and shows it to every player tracking the chunk")
    public boolean playFx(net.minecraft.world.level.Level level, String id, net.minecraft.world.phys.Vec3 pos, float yaw, float pitch, java.util.Map<String, Object> opts) {
        return com.bluelotuscoding.eidolonunchained.api.FxEffects.play(level, id, pos, yaw, pitch, opts);
    }

    @Info("playFx with no options")
    public boolean playFx(net.minecraft.world.level.Level level, String id, net.minecraft.world.phys.Vec3 pos, float yaw, float pitch) {
        return com.bluelotuscoding.eidolonunchained.api.FxEffects.play(level, id, pos, yaw, pitch, null);
    }

    @Info("Ticks to hold a chant's castFx back (pass as playFx and fxHits opts.delay) so the effect and its damage start where and when the chant ball lands: "
            + "the cast animation's release event + the ball's flight - the effect's dip frame. 0 for a chant without castFx or ball")
    public int castDelay(String chantId) {
        return com.bluelotuscoding.eidolonunchained.fx.FxBall.castDelay(com.bluelotuscoding.eidolonunchained.api.Ids.of(chantId, "chant id"));
    }

    @Info("Blocks from the entity's feet along its flat aim to the first solid block or living entity, up to max: pass it as playFx and fxHits opts.length so a ground effect stops on the hit")
    public double fxRay(net.minecraft.world.entity.Entity from, double max) {
        return com.bluelotuscoding.eidolonunchained.api.FxEffects.ray(from, max);
    }

    @Info("The point an aimed effect (fx(id).aim(blocks)) lands on: fxRay(from, max) blocks along the flat aim from the entity's feet, at its feet's height. "
            + "With nothing in range it is the full max ahead, never the caster's own spot")
    public net.minecraft.world.phys.Vec3 fxAim(net.minecraft.world.entity.Entity from, double max) {
        return com.bluelotuscoding.eidolonunchained.api.FxEffects.aimPoint(from, max);
    }

    @Info("Damage timed by the effect's damage.json (fx(id).damage(rl)): onHit(entity) runs once per entity per cast, on each spawn's tick, for living entities in that spawn's radius "
            + "(never the caster); opts: {scale: 1, length: blocks}. Use the same pos, yaw and opts as playFx. Server only")
    public boolean fxHits(net.minecraft.world.level.Level level, String id, net.minecraft.world.entity.Entity caster, net.minecraft.world.phys.Vec3 pos, float yaw,
                          java.util.Map<String, Object> opts, java.util.function.Consumer<net.minecraft.world.entity.Entity> onHit) {
        return com.bluelotuscoding.eidolonunchained.api.FxEffects.hits(level, id, caster, pos, yaw, opts, onHit);
    }

    @Info("Declare a mob caster profile: .chants(...).deity(id).mana(max, regen).castInterval(t).signDelay(t).range(min,max).requireLineOfSight(b).cooldown(spell,t).targetPolicy(p)")
    public CasterBuilder caster(String id) {
        return EUApi.caster(id);
    }

    @Info("A mob's caster state: isCaster(), profile(), chants(), setProfile(id), clearProfile(), grantChant(id), refresh()")
    public CasterHelper caster(LivingEntity entity) {
        return EUApi.caster(entity);
    }

    public List<String> casterProfiles() {
        return EUApi.casterProfiles();
    }

    @Info("Inside a cast body: shoot a projectile from the caster. .entity(id) shoots any projectile entity type (EntityJS/GeckoLib ones included); otherwise EU's chant_projectile with .color/.size/.speed/.gravity/.lifetime/.homing/.onHit")
    public ProjectileBuilder projectile(LivingEntity caster) {
        return EUApi.projectile(caster);
    }

    // ---- helpers (any script type with a server-side entity) ----

    @Info("Knowledge, reputation and soul helper of a player; the same object as player.data.eidolon")
    public PlayerHelper player(Player player) {
        return EUApi.player(player);
    }

    @Info("Dialogue: the god listens for a prayer kind, as after an effigy prayer (false when it has none or the player is mid-conversation)")
    public boolean pray(net.minecraft.server.level.ServerPlayer player, String deityId) {
        return com.bluelotuscoding.eidolonunchained.dialogue.Dialogue.pray(player, com.bluelotuscoding.eidolonunchained.api.Ids.of(deityId, "deity"), null);
    }

    @Info("Dialogue: the god judges this prayer kind now, at the player's place")
    public boolean pray(net.minecraft.server.level.ServerPlayer player, String deityId, String kind) {
        return com.bluelotuscoding.eidolonunchained.dialogue.Dialogue.pray(player, com.bluelotuscoding.eidolonunchained.api.Ids.of(deityId, "deity"), kind);
    }

    @Info("Dialogue: a talk with the god opens (the player types in chat)")
    public boolean talk(net.minecraft.server.level.ServerPlayer player, String deityId) {
        return com.bluelotuscoding.eidolonunchained.dialogue.Dialogue.talk(player, com.bluelotuscoding.eidolonunchained.api.Ids.of(deityId, "deity"));
    }

    @Info("Dialogue: the god speaks unprompted (lang keys or text); false within its speechCooldown or mid-conversation")
    public boolean speak(net.minecraft.server.level.ServerPlayer player, String deityId, String... lines) {
        var god = com.bluelotuscoding.eidolonunchained.api.Ids.of(deityId, "deity");
        var ctx = new com.bluelotuscoding.eidolonunchained.api.condition.EventContext("speech").player(player).id(god).with("deity", god);
        return com.bluelotuscoding.eidolonunchained.dialogue.Dialogue.speak(player, god, ctx, List.of(lines));
    }

    @Info("Fates (Wave D): give the player a declared fate (from a prayer answer, a talk topic or a speech trigger's .run); false when they have it or it is once and fulfilled")
    public boolean giveFate(net.minecraft.server.level.ServerPlayer player, String fateId) {
        return com.bluelotuscoding.eidolonunchained.task.Fate.give(player, com.bluelotuscoding.eidolonunchained.api.Ids.of(fateId, "fate"));
    }

    @Info("Prophecies and fates: is this one open for the player (given, not yet fulfilled)?")
    public boolean pursues(Player player, String id) {
        return com.bluelotuscoding.eidolonunchained.task.Tasks.isActive(player, com.bluelotuscoding.eidolonunchained.api.Ids.of(id, "task"));
    }

    @Info("Prophecies and fates: how many times the player has fulfilled this one")
    public int fulfilled(Player player, String id) {
        return com.bluelotuscoding.eidolonunchained.task.Tasks.completed(player, com.bluelotuscoding.eidolonunchained.api.Ids.of(id, "task"));
    }

    @Info("The Seer appears near the player (stays 5 minutes unless a prophecy keeps him); null when one is already within seer.detectRadius or there is no room")
    public com.bluelotuscoding.eidolonunchained.seer.SeerEntity summonSeer(net.minecraft.server.level.ServerPlayer player) {
        return com.bluelotuscoding.eidolonunchained.seer.Seers.summonNear(player);
    }

    @Info("Declare a divine damage (startup): .deity(god) required, .name(text); creates its damage type and <id>_damage / <id>_resistance attributes")
    public com.bluelotuscoding.eidolonunchained.api.DivineDamageBuilder divineDamage(String id) {
        return EUApi.divineDamage(id);
    }

    @Info("A damage source of any damage type id caused by an entity, for KubeJS's entity.hurt(source, amount); divine damages get EU's divine handling")
    public net.minecraft.world.damagesource.DamageSource damageSource(String typeId, net.minecraft.world.entity.Entity attacker) {
        return com.bluelotuscoding.eidolonunchained.damage.DivineDamages.source(com.bluelotuscoding.eidolonunchained.api.Ids.of(typeId, "damage type"), attacker.level(), attacker);
    }

    @Info("The same with no attacker (environmental)")
    public net.minecraft.world.damagesource.DamageSource damageSource(String typeId, net.minecraft.world.level.Level level) {
        return com.bluelotuscoding.eidolonunchained.damage.DivineDamages.source(com.bluelotuscoding.eidolonunchained.api.Ids.of(typeId, "damage type"), level, null);
    }

    @Info("An extra divine hit dealt after this tick's hit, past the target's hurt cooldown (e.g. inside a hexblade's .onHit, where entity.hurt would be absorbed by the melee hit). Unknown damage ids and amounts <= 0 are ignored")
    public void divineHit(net.minecraft.world.entity.LivingEntity target, net.minecraft.world.entity.LivingEntity attacker, String damageId, float amount) {
        com.bluelotuscoding.eidolonunchained.damage.DivineDamages.queueHit(target, attacker, com.bluelotuscoding.eidolonunchained.api.Ids.of(damageId, "damage type"), amount);
    }

    @dev.latvian.mods.kubejs.typings.Info("The patron of a player or mob ('ns:id'), or null (D55)")
    public String patronOf(net.minecraft.world.entity.Entity entity) {
        var id = com.bluelotuscoding.eidolonunchained.patron.Patrons.patronOf(entity);
        return id == null ? null : id.toString();
    }

    @Info("A player's or mob's reputation with a god. A mob keeps its own: a thrall gains config thralls.reputationShare of what its owner gains with the god it follows, and its hexblade uses it")
    public double reputationOf(LivingEntity entity, String deity) {
        return com.bluelotuscoding.eidolonunchained.patron.Patrons.reputationOf(entity, new net.minecraft.resources.ResourceLocation(deity));
    }

    @Info("Sets a mob's own reputation with a god (0 clears it), e.g. to give a boss the rank to enthrall (config thralls.mobThrallLimit). Players: use Eidolon's reputation instead")
    public void setMobReputation(LivingEntity mob, String deity, double value) {
        if (mob instanceof net.minecraft.world.entity.player.Player) throw new IllegalArgumentException("setMobReputation: a player's reputation is Eidolon's");
        com.bluelotuscoding.eidolonunchained.patron.Patrons.setMobReputation(mob, new net.minecraft.resources.ResourceLocation(deity), value);
    }

    @Info("Enthrall a mob to an owner (player or mob), as Eidolon's Enthrall chant does, for any pathfinding mob: it follows and defends its owner. Fires the 'enthrall' discovery for a player owner. False for players, the owner itself or a dead target, a boss bound by a mob that is not one, or a god's follower when the owner's reputation is below its .enthrallAt")
    public boolean enthrall(LivingEntity owner, LivingEntity target) {
        return com.bluelotuscoding.eidolonunchained.thrall.Thralls.enthrall(owner, target);
    }

    @Info("Summon a mob (any entity type id, bosses too) at a block position: finalized as a summoned mob and enthralled to the owner, as a chant's cast hook would. Returns the entity, or null (nothing spawned) for an unknown type or when the owner is below the .enthrallAt reputation of the god the mob follows")
    public net.minecraft.world.entity.Entity summon(LivingEntity owner, String entityType, net.minecraft.core.BlockPos pos) {
        var id = com.bluelotuscoding.eidolonunchained.api.Ids.of(entityType, "entity type");
        if (!net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.containsKey(id)) throw new IllegalArgumentException("Eidolon Unchained: summon: unknown entity type '" + entityType + "'");
        var type = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(id);
        return com.bluelotuscoding.eidolonunchained.thrall.Thralls.summon(owner, type, pos);
    }

    @Info("Open the thrall screen (rename, gear for humanoid thralls, a 9-slot bag, live stats) for the thrall's owner. False, nothing opens, unless the entity is a living thrall of that player within 8 blocks")
    public boolean openThrallScreen(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity entity) {
        return com.bluelotuscoding.eidolonunchained.thrall.ThrallScreens.open(player, entity);
    }

    @Info("Eidolon's soul of any living entity: mana, maxMana, takeMana, giveMana, setMaxMana, ethereal health")
    public SoulHelper soul(LivingEntity entity) {
        return EUApi.soul(entity);
    }

    @Info("Imbued chants on a weapon and Deity's Protection on a piece: chants(), active(), imbue(id), cast(player), protect(id), protectionChant()")
    public com.bluelotuscoding.eidolonunchained.api.ImbueHelper imbued(net.minecraft.world.item.ItemStack stack) {
        return EUApi.imbued(stack);
    }

    @Info("A hexblade (scripted 'eidolonunchained:hexblade' item or a Hexblades Renewed blade): isHexblade(), isAwakened(), elementalPower(), deity(), setAwakened(player, b)")
    public com.bluelotuscoding.eidolonunchained.api.HexbladeHelper hexblade(net.minecraft.world.item.ItemStack stack) {
        return EUApi.hexblade(stack);
    }

    @Info("What hex suit a player wears and what it does now: suit(), crestLit(), bonusActive(), spiritForm()")
    public com.bluelotuscoding.eidolonunchained.api.HexSuitHelper hexSuit(net.minecraft.world.entity.player.Player player) {
        return EUApi.hexSuit(player);
    }

    @Info("A written chant scroll (Eidolon's item) for a chant that has a recipe; empty otherwise")
    public net.minecraft.world.item.ItemStack scroll(String chantId) {
        return EUApi.scroll(chantId);
    }

    public boolean hexbladesLoaded() {
        return com.bluelotuscoding.eidolonunchained.api.HexbladeHelper.hexbladesLoaded();
    }

    // ---- lookups ----

    public List<String> signs() {
        return EUApi.signs();
    }

    public Sign findSign(String id) {
        return EUApi.findSign(id);
    }

    public List<String> runes() {
        return EUApi.runes();
    }

    public Rune findRune(String id) {
        return EUApi.findRune(id);
    }

    public List<String> researches() {
        return EUApi.researches();
    }

    @Info("Ids of every registered chant, Eidolon's and scripted")
    public List<String> chants() {
        return EUApi.spells();
    }

    public List<String> rituals() {
        return EUApi.rituals();
    }

    public List<String> deities() {
        return EUApi.deities();
    }

    public Deity findDeity(String id) {
        return EUApi.findDeity(id);
    }

    @Info("Stage ids of a deity's progression, lowest reputation first")
    public List<String> stages(String deityId) {
        return EUApi.stages(deityId);
    }

    @Info("The avatar model id a script gave a deity, or null")
    public String deityModel(String deityId) {
        return EUApi.deityModel(deityId);
    }

    // ---- Phase 1: diagnostics ----

    public String version() {
        return EidolonUnchained.version();
    }

    public String eidolonVersion() {
        return EidolonUnchained.modVersion("eidolon");
    }

    public boolean isLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    public String apiReport() {
        return EidolonApiValidation.report();
    }

    public void log(String message) {
        EidolonUnchained.LOGGER.info("[script] {}", message);
    }
}
