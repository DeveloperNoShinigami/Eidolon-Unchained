package com.bluelotuscoding.eidolonunchained.fx;

import com.bluelotuscoding.eidolonunchained.EUConfig;
import com.bluelotuscoding.eidolonunchained.api.FxEffects;
import com.bluelotuscoding.eidolonunchained.api.ScriptedSpell;
import elucent.eidolon.api.spells.Sign;
import elucent.eidolon.api.spells.Spell;
import elucent.eidolon.registries.Spells;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One chant's cast in ticks from its first sign, built up as a scripted or imbued cast is (PlayerChantState.castSpell):
 * the one timing the game and the codex page share, so a page tick is a game tick. Sign {@code i} shows at {@code i *
 * signEvery}; after the last the chant winds up for the spell's delay; at {@link #cast} the ring ends, the cast animation
 * starts and the spell casts. With a castFx ball the ring's signs collapse into it over {@link #collapse} ticks, it leaves
 * the hand on the cast animation's release event ({@link #release}, its Bedrock timeline) and lands {@link #flight} ticks
 * later on the dip point ({@link #dip}); the castFx starts {@link #fxDelay} after the cast so its dip row starts there.
 */
public record ChantTimeline(ResourceLocation spell, List<Sign> signs, String chantAnimation, String castAnimation, String castFx,
                            int signEvery, int cast, int collapse, int release, int flight, int fxDelay, int impact) {
    /** Ticks a cast ring without a ball takes to pull its signs into its centre and go out. */
    public static final int COLLAPSE_PLAIN = 4;
    /** Blocks ahead of the caster the codex page's target stands (and the checks' dummy): aimed casts land on it. */
    public static final double TARGET = 5;
    /** The page's and the checks' target: MmmMmmMmmMmm's training dummy when it is installed, else a husk. */
    public static final ResourceLocation TARGET_DUMMY = new ResourceLocation("dummmmmmy", "target_dummy");

    public static net.minecraft.world.entity.EntityType<?> targetType() {
        var reg = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES;
        return reg.containsKey(TARGET_DUMMY) ? reg.getValue(TARGET_DUMMY) : net.minecraft.world.entity.EntityType.HUSK;
    }

    /** The ticks between built-up signs (config chantBuildSignDelayTicks). */
    public static int signDelay() {
        return EUConfig.CHANT_BUILD_SIGN_DELAY_TICKS.get();
    }

    /** The wind-up from the last sign to the cast: the spell's delay. */
    public static int windup(Spell spell) {
        return Math.max(0, spell.getDelay());
    }

    /** The ball a castFx carries (its fx's ball.json), or null. */
    public static @Nullable FxBall ball(String castFx) {
        var rl = castFx == null || castFx.isEmpty() ? null : ResourceLocation.tryParse(castFx);
        var def = rl == null ? null : FxEffects.DEFS.get(rl);
        return def == null ? null : def.ball();
    }

    public static int collapse(@Nullable FxBall ball) {
        return ball != null ? ball.collapse() : COLLAPSE_PLAIN;
    }

    /** Ticks from the cast to the ball leaving the hand: the cast animation's release event. */
    public static int release(String castAnimation) {
        return FxBall.releaseTick(castAnimation);
    }

    public static int flight(@Nullable FxBall ball) {
        return ball == null ? 0 : ball.flightTicks();
    }

    public int sign(int i) {
        return i * signEvery;
    }

    /** The tick the last sign is followed by the wind-up (the ring pulses until the cast). */
    public int windupStart() {
        return signs.size() * signEvery;
    }

    /** The tick the ball lands (the cast without a ball). */
    public int dip() {
        return cast + release + flight;
    }

    public int fxStart() {
        return cast + fxDelay;
    }

    /**
     * What the caster's clients are told and when: the chant state packets a built-up cast sends (PlayerChantState.sync),
     * in order. The codex page plays exactly these; the game test compares them with the server's real packets.
     */
    public List<Sync> syncs() {
        var out = new ArrayList<Sync>();
        for (int i = 0; i < signs.size(); i++) out.add(new Sync(sign(i), ids(i + 1), false, chantAnimation, castFx));
        out.add(new Sync(windupStart(), ids(signs.size()), true, chantAnimation, castFx));
        out.add(new Sync(cast, List.of(), true, castAnimation, castFx));
        return out;
    }

    private List<String> ids(int n) {
        return signs.subList(0, n).stream().map(s -> s.getRegistryName().toString()).toList();
    }

    /** One chant state packet: its tick, the ring's signs, winding (with no signs: just cast), the body animation, the castFx. */
    public record Sync(int tick, List<String> signs, boolean winding, String anim, String fx) {
    }

    /** The spell's chant recipe signs (recipe id = spell id), from the server's recipes or the client level's synced ones. */
    public static List<Sign> signsOf(ResourceLocation spell, RecipeManager recipes) {
        for (var type : Spells.chantTypes)
            for (var recipe : recipes.getAllRecipesFor(type))
                if (recipe.getId().equals(spell)) return List.of(recipe.signs());
        return List.of();
    }

    /** The timeline of a spell with a chant recipe, or null when it has none. */
    public static @Nullable ChantTimeline of(Spell spell, RecipeManager recipes) {
        var signs = signsOf(spell.getRegistryName(), recipes);
        if (signs.isEmpty()) return null;
        String chant = ScriptedSpell.animation(spell, false), castAnim = ScriptedSpell.animation(spell, true), fx = ScriptedSpell.castFx(spell);
        var ball = ball(fx);
        int every = signDelay(), cast = signs.size() * every + windup(spell);
        int release = ball == null ? 0 : release(castAnim), flight = flight(ball);
        int fxDelay = FxBall.castDelay(spell.getRegistryName());
        // the impact: the castFx's first strike (its damage file), else where the ball lands, else the cast
        var def = fx.isEmpty() ? null : FxEffects.DEFS.get(new ResourceLocation(fx));
        var spawns = def == null ? List.<com.bluelotuscoding.eidolonunchained.fx.FxHits.Spawn>of() : def.spawns();
        int impact = !spawns.isEmpty() ? cast + fxDelay + Math.round(spawns.get(0).tick()) : cast + release + flight;
        return new ChantTimeline(spell.getRegistryName(), signs, chant, castAnim, fx, every, cast, collapse(ball), release, flight, fxDelay, impact);
    }
}
