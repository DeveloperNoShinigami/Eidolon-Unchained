package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.FxEffects;
import com.bluelotuscoding.eidolonunchained.fx.FxLights;
import com.bluelotuscoding.eidolonunchained.network.FxPlayPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;

/**
 * The effect player's server side with the example eu_examples:ice_cast_test: the play packet reaches a tracking player
 * and round-trips, the sequence's light pools are placed into air only and always removed (curve end, chunk unload,
 * level clear / server stop).
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class FxGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final String ICE = "eu_examples:ice_cast_test";
    private static final ResourceLocation EU_CHANNEL = new ResourceLocation(EidolonUnchained.MOD_ID, "main");
    private static final int FX_PLAY_ID = 10;      // FxPlayPacket's discriminator in EUNetwork (the eleventh message)

    public FxGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("a", "fx.play_packet", FxGameTests::packet));
        t.add(test("b", "fx.light_placed_and_removed", FxGameTests::lightCycle));
        t.add(test("c", "fx.light_only_into_air", FxGameTests::onlyAir));
        t.add(test("d", "fx.chunk_unload_and_stop_remove_light", FxGameTests::unload));
        t.add(test("e", "fx.winter_wave_resolves", FxGameTests::frostResolves));
        t.add(test("f", "fx.winter_wave_stops_on_hit", FxGameTests::frostStops));
        t.add(test("g", "fx.winter_wave_hits_once_in_radius", FxGameTests::frostRadius));
        t.add(test("m", "fx.winter_wave_freezes_what_stops_it", FxGameTests::frostFreezesBlocker));
        t.add(test("n", "fx.damage_fire_burns_what_it_hits", FxGameTests::damageFire));
        t.add(new TestFunction(EidolonUnchained.MOD_ID + "_fx_h", EidolonUnchained.MOD_ID + ".fx.winter_wave_runs_along_the_look", STRUCTURE, 200, 0, true, FxGameTests::frostAims));
        t.add(new TestFunction(EidolonUnchained.MOD_ID + "_fx_i", EidolonUnchained.MOD_ID + ".fx.winter_wave_chant_animations_sync", STRUCTURE, 200, 0, true, FxGameTests::chantAnimations));
        t.add(test("j", "fx.winter_wave_ball_size_per_sign", FxGameTests::ballSizes));
        t.add(test("k", "fx.winter_wave_release_to_dip", FxGameTests::releaseToDip));
        t.add(new TestFunction(EidolonUnchained.MOD_ID + "_fx_l", EidolonUnchained.MOD_ID + ".fx.every_chant_codex_page_plays_the_game_cast", STRUCTURE, 400, 0, true, FxGameTests::codexPagesMatch));
        return EUGameTests.only(t);
    }

    /**
     * Every scripted chant spell's codex cast page (FxCodexPage) plays the game's cast: the page is driven only by the
     * spell's {@link com.bluelotuscoding.eidolonunchained.fx.ChantTimeline}, so each spell is cast for real here (built up
     * as a scripted cast, one test player each) and the chant state packets the server sends are compared with the
     * timeline's syncs, tick for tick (the signs, the wind-up, the cast; the ring's signs, the body animation, the castFx).
     * The pose source is the spell's own Player Animator ids; a castFx spell's effect waits the timeline's fxDelay (the
     * real play packet) and its first strike is the timeline's impact; the ball's release, flight and dip are the
     * timeline's. Every chant spell players can learn (not .testOnly()) has a working cast page (a scripted chapter's
     * or the automatic Chant Casts chapter's): one without fails here. Each spell's castFx resolves, a castFx spell that
     * can be cast here is cast for real and must send its play packet, and the packets' server-tick stamps put the
     * client's effect age at 0 on the timeline's fxStart and the ring's cast on the cast tick.
     */
    private static void codexPagesMatch(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var rm = server.getRecipeManager();
        var spells = new ArrayList<elucent.eidolon.api.spells.Spell>(com.bluelotuscoding.eidolonunchained.api.ScriptedSpell.chants());
        check(h, spells.size() >= 3, "the examples register scripted chant spells: " + spells.size());

        // the codex: every chant page whose spell has a castFx has a cast page, no chant without one gets a page, and each
        // cast page's spell has a timeline and its castFx resolves
        java.util.function.Function<String, Boolean> hasFx = id -> !com.bluelotuscoding.eidolonunchained.api.ScriptedSpell.castFx(elucent.eidolon.registries.Spells.find(new ResourceLocation(id))).isEmpty();
        var paged = new java.util.HashSet<String>();
        for (var d : com.bluelotuscoding.eidolonunchained.api.codex.CodexDecls.allChapters()) {
            var pages = com.bluelotuscoding.eidolonunchained.api.codex.CodexDecls.withFxPages(d);
            var fxFor = new java.util.HashSet<String>();
            for (var p : pages) if (p.kind().equals("fx")) fxFor.add(p.args().get(1));
            for (int i = 0; i < pages.size(); i++) {
                var p = pages.get(i);
                if (p.kind().equals("chant")) check(h, fxFor.contains(new ResourceLocation(p.args().get(1)).toString()) == hasFx.apply(p.args().get(1)), d.id + ": the chant page of " + p.args().get(1) + " has a cast page exactly when it has a castFx");
                if (p.kind().equals("chant") && hasFx.apply(p.args().get(1))) {
                    var next = i + 1 < pages.size() ? pages.get(i + 1) : null;
                    check(h, next != null && next.kind().equals("fx") && new ResourceLocation(next.args().get(1)).equals(new ResourceLocation(p.args().get(1))), d.id + ": the cast page of " + p.args().get(1) + " comes right after its chant page");
                }
                if (!p.kind().equals("fx")) continue;
                var spell = elucent.eidolon.registries.Spells.find(new ResourceLocation(p.args().get(1)));
                var tl = spell == null ? null : com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.of(spell, rm);
                check(h, tl != null, d.id + ": the cast page's spell " + p.args().get(1) + " has a chant to play");
                check(h, !tl.castFx().isEmpty(), d.id + ": the cast page's spell " + p.args().get(1) + " has a castFx");
                var def = FxEffects.DEFS.get(new ResourceLocation(tl.castFx()));
                check(h, def != null && (def.sequence() != null || def.geo != null), d.id + ": " + p.args().get(1) + "'s castFx " + tl.castFx() + " is a declared effect with data");
                paged.add(p.args().get(1));
            }
        }
        for (var s : spells)
            check(h, paged.contains(s.getRegistryName().toString()) == hasFx.apply(s.getRegistryName().toString()), s.getRegistryName() + ": a codex cast page exactly when the chant has a castFx");
        EidolonUnchained.LOGGER.info("[codex fx] cast pages for {}", paged);

        int longest = 0;
        var timelines = new ArrayList<com.bluelotuscoding.eidolonunchained.fx.ChantTimeline>();
        for (var spell : spells) {
            var tl = com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.of(spell, rm);
            String id = spell.getRegistryName().toString();
            check(h, tl != null, id + ": a timeline");
            check(h, tl.signs().equals(com.bluelotuscoding.eidolonunchained.api.ChantSync.sequenceOf(spell.getRegistryName())), id + ": the timeline's signs are the chant recipe's");
            String chant = com.bluelotuscoding.eidolonunchained.api.ScriptedSpell.animation(spell, false), cast = com.bluelotuscoding.eidolonunchained.api.ScriptedSpell.animation(spell, true);
            check(h, tl.chantAnimation().equals(chant) && tl.castAnimation().equals(cast), id + ": the page's poses are the spell's Player Animator ids");
            for (var s : tl.syncs())
                check(h, s.anim().equals(s.winding() && s.signs().isEmpty() ? cast : chant), id + ": the page poses the figure only with the spell's ids: " + s);
            var ball = com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.ball(tl.castFx());
            check(h, tl.collapse() == (ball != null ? ball.collapse() : com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.COLLAPSE_PLAIN), id + ": collapse " + tl.collapse());
            check(h, tl.release() == (ball == null ? 0 : com.bluelotuscoding.eidolonunchained.fx.FxBall.releaseTick(cast)) && tl.flight() == (ball == null ? 0 : ball.flightTicks())
                    && tl.dip() == tl.cast() + tl.release() + tl.flight(), id + ": release " + tl.release() + ", flight " + tl.flight() + ", dip " + tl.dip());
            check(h, tl.fxDelay() == com.bluelotuscoding.eidolonunchained.fx.FxBall.castDelay(spell.getRegistryName()), id + ": the effect's delay is castDelay");
            longest = Math.max(longest, tl.cast());
            timelines.add(tl);
        }

        // each spell cast for real by its own test player, its packets stamped with game ticks from the cast's start
        var runs = new ArrayList<Runnable>();
        var players = new ArrayList<net.minecraft.server.level.ServerPlayer>();
        var realCasts = new ArrayList<String>();
        boolean[] over = {false};
        int lane = 0;
        for (var tl : timelines) {
            var spell = elucent.eidolon.registries.Spells.find(tl.spell());
            String id = tl.spell().toString();
            var p = player(h);
            players.add(p);
            // one lane per spell, 4 blocks apart along X (all face +Z): every play packet reaches every test player, so
            // each caster's is told apart by where it lands; the page's target (the training dummy) stands ChantTimeline.TARGET ahead
            p.teleportTo(p.getX() + 4 * lane++, p.getY(), p.getZ());
            // aim rays (rayTrace, fxAim) follow the head (getViewVector uses yHeadRot): a mock player's never turns on its own
            p.setYRot(0);
            p.setXRot(0);
            p.setYHeadRot(0);
            p.yHeadRotO = p.yRotO = p.xRotO = 0;
            p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);          // call_storm: rain or creative
            CastingGameTests.setMana(p, 1000, 1000);
            var deity = ((com.bluelotuscoding.eidolonunchained.api.ScriptedSpell) spell).deity();
            if (deity != null) {
                if (deity.toString().equals("eu_examples:apostle_of_the_soul_deity")) ThrallGameTests.pledgeApostle(h, p);   // his stages need his research and sign, or reputation stops at 10
                else com.bluelotuscoding.eidolonunchained.patron.Patrons.pledge(p, deity);
                com.bluelotuscoding.eidolonunchained.patron.Patrons.setReputation(p, deity, 50);
            }
            // the lane is outside the structure, which GameTest clears: the last run's dummies (they never despawn) go first
            for (var old : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(1.5, 2, 12), e -> !(e instanceof net.minecraft.world.entity.player.Player))) old.discard();
            var husk = (net.minecraft.world.entity.Mob) com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.targetType().create(h.getLevel());   // the page's target: the training dummy
            husk.setNoAi(true);
            husk.moveTo(p.getX(), p.getY(), p.getZ() + com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.TARGET, 180, 0);
            // the lane reaches past this test's structure: a clear corridor to the target (a neighbouring test's blocks would
            // stop the aim's ray), and a floor under it (a dummy with nothing under it falls apart)
            for (var bp : BlockPos.betweenClosed(p.blockPosition().offset(-1, 0, 1), husk.blockPosition().offset(1, 2, 1)))
                h.getLevel().setBlockAndUpdate(bp, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            for (var bp : BlockPos.betweenClosed(p.blockPosition().offset(-1, -1, 0), husk.blockPosition().offset(1, -1, 1)))
                h.getLevel().setBlockAndUpdate(bp, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            h.getLevel().addFreshEntity(husk);
            h.getLevel().getChunkSource().move(p);
            // a castFx spell this player can cast casts for real (its play packet); others run a no-op in its place
            boolean realCast = !tl.castFx().isEmpty() && ((com.bluelotuscoding.eidolonunchained.api.ScriptedSpell) spell).canCast(h.getLevel(), p.blockPosition(), p);
            if (realCast) realCasts.add(id);
            var got = new ArrayList<com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.Sync>();
            int[] fxDelay = {-1}, fxTick = {-1};
            long[] t0 = {-1}, fxStamp = {-1}, castStamp = {-1};
            FxPlayPacket[] fx = {null};
            double laneX = p.getX();
            Runnable read = () -> {
                for (Object m : EUGameTests.outbound(p)) {
                    if (!(m instanceof ClientboundCustomPayloadPacket c) || !EU_CHANNEL.equals(c.getIdentifier())) continue;
                    var buf = new FriendlyByteBuf(c.getData().copy());
                    try {
                        int pid = buf.readUnsignedByte();
                        if (pid == CHANT_STATE_ID) {
                            var cs = com.bluelotuscoding.eidolonunchained.network.ChantStatePacket.decode(buf);
                            if (cs.entityId() == p.getId()) {
                                got.add(new com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.Sync((int) (h.getLevel().getGameTime() - t0[0]), cs.signs(), cs.winding(), cs.anim(), cs.fx()));
                                if (cs.winding() && cs.signs().isEmpty()) castStamp[0] = cs.tick() - t0[0];
                            }
                        } else if (pid == FX_PLAY_ID && fx[0] == null) {
                            var f = FxPlayPacket.decode(buf);
                            if (f.id().toString().equals(tl.castFx()) && Math.abs(f.x() - laneX) < 2) {
                                fx[0] = f;
                                fxDelay[0] = f.delay();
                                fxTick[0] = (int) (h.getLevel().getGameTime() - t0[0]);
                                fxStamp[0] = f.tick() - t0[0];
                            }
                        }
                    } finally {
                        buf.release();
                    }
                }
            };
            EUGameTests.outbound(p);
            t0[0] = h.getLevel().getGameTime();
            boolean started = com.bluelotuscoding.eidolonunchained.casting.PlayerChantState.of(p).castSpell(spell, tl.signs(), realCast ? null : () -> { });
            read.run();
            // the chant's tick and the read in one callback: GameTest keeps per-tick callbacks in a hash map, so two
            // separate ones run in no fixed order and a packet sent after its read would be stamped a tick late
            h.onEachTick(() -> {
                if (over[0] || p.isRemoved()) return;
                com.bluelotuscoding.eidolonunchained.casting.ChantServerEvents.onPlayerTick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(net.minecraftforge.event.TickEvent.Phase.END, p));
                read.run();
            });
            runs.add(() -> {
                check(h, started, id + ": the chant starts");
                check(h, got.equals(tl.syncs()), id + ": the server's chant state packets are the page's syncs\n  server " + got + "\n  page   " + tl.syncs());
                check(h, castStamp[0] == tl.cast(), id + ": the ring's cast packet is stamped with the cast tick " + tl.cast() + ": " + castStamp[0]);
                if (realCast) {
                    check(h, fx[0] != null, id + ": the cast sent its effect " + tl.castFx() + " (a real cast must play its castFx); mobs in its lane " + h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(3, 2, 10), e -> e != p).stream().map(e -> e.getType().toShortString() + "#" + e.getId() + "@" + e.position() + (e.isRemoved() ? " removed" : "") + " pickable " + e.isPickable() + " alive " + e.isAlive() + " sameLevel " + (e.level() == p.level()) + " inGetEntities " + p.level().getEntities(p, p.getBoundingBox().inflate(1.5, 2, 12)).contains(e) + " clip " + e.getBoundingBox().clip(p.getEyePosition(), p.getEyePosition().add(0, 0, 12)).isPresent()).toList()
                            + "; entity ray " + net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(p, p.getEyePosition(), p.getEyePosition().add(p.getViewVector(1).scale(12)), p.getBoundingBox().expandTowards(p.getViewVector(1).scale(12)).inflate(1), e -> !e.isSpectator() && e.isPickable(), 144)
                            + "; player at " + p.position() + " rot " + p.getYRot() + "/" + p.getXRot() + " pose " + p.getPose() + " eye " + p.getEyePosition() + " block ray " + p.pick(12, 0, false).getLocation());
                    check(h, fxDelay[0] == tl.fxDelay(), id + ": the effect played with the timeline's delay " + tl.fxDelay() + ": " + fxDelay[0]);
                    check(h, fxTick[0] == tl.cast(), id + ": the effect's play packet goes out on the cast tick " + tl.cast() + ": " + fxTick[0]);
                    check(h, fxStamp[0] == tl.cast(), id + ": the play packet is stamped with the cast tick " + tl.cast() + ": " + fxStamp[0]);
                    // the client's start age: whenever the packet arrives, the effect is at age 0 on the timeline's fxStart
                    for (int late = 0; late <= 3; late++)
                        check(h, fx[0].startAge(t0[0] + tl.cast() + late) == late - tl.fxDelay(), id + ": a packet " + late + " ticks late starts at age " + (late - tl.fxDelay()));
                    check(h, fx[0].startAge(t0[0] + tl.fxStart()) == 0, id + ": the client's effect is at age 0 on fxStart " + tl.fxStart());
                    var def = FxEffects.DEFS.get(new ResourceLocation(tl.castFx()));
                    // where the page plays it against its target (FxCodexPage): an aimed cast in range lands on the husk, a row stops at its face
                    double face = com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.TARGET - husk.getBbWidth() / 2;
                    if (def.aim && def.range >= face)
                        check(h, new net.minecraft.world.phys.Vec3(fx[0].x(), fx[0].y(), fx[0].z()).distanceTo(husk.position()) < 0.05,
                                id + ": the aimed cast lands on its target " + husk.position() + ": " + fx[0].x() + ", " + fx[0].y() + ", " + fx[0].z());
                    else if (!def.aim && def.range >= 0)
                        check(h, Math.abs(fx[0].length() - Math.min(def.range, face)) < 0.05, id + ": the row stops at its target's face " + Math.min(def.range, face) + ": " + fx[0].length());
                    if (!def.spawns().isEmpty())
                        check(h, tl.impact() == tl.cast() + fxDelay[0] + Math.round(def.spawns().get(0).tick()), id + ": the first strike is the timeline's impact " + tl.impact());
                }
            });
        }
        EidolonUnchained.LOGGER.info("[codex fx] cast for real (castFx played): {}", realCasts);
        h.runAfterDelay(longest + 12, () -> {
            try {
                for (var r : runs) r.run();
            } finally {
                over[0] = true;
                for (var p : players) {   // the lanes' dummies, guards and spears: nothing left outside the structure
                    for (var e : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(1.5, 2, 12), e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
                    leave(p);
                }
            }
            h.succeed();
        });
    }

    /**
     * Winter Wave names its Player Animator animations (.chantAnimation / .castAnimation): the real chant's state
     * packets carry the chant animation while its signs show and the cast animation on the packet that ends it cast, the
     * cast runs on a server without Player Animator (this one has no client), the packets name the ball's effect, and the
     * effect waits castDelay for the ball.
     */
    private static void chantAnimations(GameTestHelper h) {
        var p = player(h);
        CastingGameTests.setMana(p, 100, 100);
        CastingGameTests.tickChant(h, p);
        h.getLevel().getChunkSource().move(p);                     // tracking its chunk: the effect's play packet goes to trackers
        var spell = elucent.eidolon.registries.Spells.find(new ResourceLocation(WINTER_WAVE));
        String chant = "eu_examples:winter_wave_chant", cast = "eu_examples:winter_wave_cast";
        check(h, chant.equals(com.bluelotuscoding.eidolonunchained.api.ScriptedSpell.animation(spell, false))
                && cast.equals(com.bluelotuscoding.eidolonunchained.api.ScriptedSpell.animation(spell, true)), "the chant script set both animation ids");
        List<String> during = new ArrayList<>(), duringFx = new ArrayList<>();
        String[] ended = {null}, endedFx = {null};
        int[] delay = {-1};
        boolean[] done = {false};
        EUGameTests.outbound(p);
        check(h, com.bluelotuscoding.eidolonunchained.casting.PlayerChantState.of(p).castSpell(spell,
                com.bluelotuscoding.eidolonunchained.api.ChantSync.sequenceOf(spell.getRegistryName())), "the frost chant starts");
        h.onEachTick(() -> {
            if (done[0]) return;                                   // the player has left
            for (Object m : EUGameTests.outbound(p)) {
                if (!(m instanceof ClientboundCustomPayloadPacket c) || !EU_CHANNEL.equals(c.getIdentifier())) continue;
                var buf = new FriendlyByteBuf(c.getData().copy());
                try {
                    int id = buf.readUnsignedByte();
                    if (id == CHANT_STATE_ID) {
                        var cs = com.bluelotuscoding.eidolonunchained.network.ChantStatePacket.decode(buf);
                        if (cs.entityId() != p.getId()) continue;
                        if (!cs.signs().isEmpty()) { during.add(cs.anim()); duringFx.add(cs.fx()); }
                        else if (cs.winding()) { ended[0] = cs.anim(); endedFx[0] = cs.fx(); }
                    } else if (id == FX_PLAY_ID) delay[0] = FxPlayPacket.decode(buf).delay();
                } finally {
                    buf.release();
                }
            }
        });
        h.runAfterDelay(CastingGameTests.window(spell) + 10, () -> {
            try {
                check(h, !during.isEmpty() && during.stream().allMatch(chant::equals), "every packet while the signs show names the chant animation: " + during);
                check(h, cast.equals(ended[0]), "the packet that ends the ring cast names the cast animation: " + ended[0]);
                check(h, !duringFx.isEmpty() && duringFx.stream().allMatch(WINTER_WAVE::equals) && WINTER_WAVE.equals(endedFx[0]), "every packet names the chant ball's effect (castFx): " + duringFx + " / " + endedFx[0]);
                int want = com.bluelotuscoding.eidolonunchained.fx.FxBall.castDelay(new ResourceLocation(WINTER_WAVE));
                check(h, delay[0] == want, "the effect waits castDelay (" + want + " ticks) for the ball: " + delay[0]);
            } finally {
                done[0] = true;
                leave(p);
            }
            h.succeed();
        });
    }
    private static final int CHANT_STATE_ID = 1;     // ChantStatePacket's discriminator in EUNetwork

    private static TestFunction test(String batch, String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_fx_" + batch, EidolonUnchained.MOD_ID + "." + name, STRUCTURE, 120, 0, true, fn);
    }

    private static Vec3 origin(GameTestHelper h) {
        var p = h.absolutePos(new BlockPos(2, 1, 2));
        return new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
    }

    /** Our light blocks in this level now, by position. */
    private static final String WINTER_WAVE = "eu_examples:winter_wave";

    private static Map<BlockPos, Integer> lights(ServerLevel level) {
        var m = FxLights.PLACED.get(level);
        return m == null ? Map.of() : new HashMap<>(m);
    }

    private static void packet(GameTestHelper h) {
        var p = player(h);
        try {
            check(h, FxEffects.DEFS.containsKey(new ResourceLocation(ICE)), "the example startup script declared " + ICE);
            check(h, FxEffects.DEFS.get(new ResourceLocation(ICE)).sequence() != null, "the server reads the sequence and anchors from kubejs/assets");
            var at = origin(h);
            p.teleportTo(h.getLevel(), at.x, at.y, at.z, 0, 0);
            h.getLevel().getChunkSource().move(p);   // a test player never ticks: track the chunk the effect plays in
            EUGameTests.outbound(p);
            check(h, FxEffects.play(h.getLevel(), ICE, at, 90, 0, Map.of("scale", 1.5, "seed", 7, "anchors", Map.of("impact", List.of(at.x, at.y + 2, at.z)))), "playFx accepts the effect");
            check(h, !FxEffects.play(h.getLevel(), "eu_examples:no_such_fx", at, 0, 0, null), "an unknown id is refused");
            List<FxPlayPacket> got = new ArrayList<>();
            for (Object m : EUGameTests.outbound(p)) {
                if (!(m instanceof ClientboundCustomPayloadPacket c) || !EU_CHANNEL.equals(c.getIdentifier())) continue;
                var buf = new FriendlyByteBuf(c.getData().copy());
                try {
                    if (buf.readUnsignedByte() == FX_PLAY_ID) got.add(FxPlayPacket.decode(buf));
                } finally {
                    buf.release();
                }
            }
            check(h, got.size() == 1, "the tracking player got exactly one play packet, got " + got.size());
            var g = got.get(0);
            check(h, g.id().toString().equals(ICE) && Math.abs(g.x() - at.x) < 1e-6 && g.yaw() == 90 && g.scale() == 1.5f && g.seed() == 7, "packet fields: " + g);
            // the impact override is sent in model units: 2 blocks up at scale 1.5 = 2 * 16 / 1.5 units
            float[] imp = g.anchors().get("impact");
            check(h, imp != null && Math.abs(imp[1] - 2 * 16 / 1.5f) < 1e-3 && Math.abs(imp[0]) < 1e-3 && Math.abs(imp[2]) < 1e-3, "impact override in model units");
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            FxPlayPacket.encode(g, buf);
            var back = FxPlayPacket.decode(buf);
            check(h, back.id().equals(g.id()) && back.z() == g.z() && back.anchors().get("impact")[1] == imp[1], "the packet round-trips");
            FxLights.clear(h.getLevel());
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void lightCycle(GameTestHelper h) {
        var level = h.getLevel();
        FxEffects.play(level, ICE, origin(h), 0, 0, null);
        // frame 13 (tick ~11): the impact pool (level 12) and the first row pools are lit
        h.runAfterDelay(12, () -> {
            var lit = lights(level);
            check(h, !lit.isEmpty(), "light pools placed at the impact");
            for (var e : lit.entrySet()) {
                var s = level.getBlockState(e.getKey());
                check(h, s.is(Blocks.LIGHT) && s.getValue(LightBlock.LEVEL).equals(e.getValue()), "a light block of level " + e.getValue() + " at " + e.getKey());
            }
            check(h, lit.values().stream().anyMatch(v -> v >= 10), "the impact pool is bright (>= 10): " + lit.values());
            h.runAfterDelay(20, () -> {      // the sequence ends at frame 24 (tick 20)
                for (var pos : lit.keySet()) check(h, level.getBlockState(pos).isAir(), "light removed at " + pos);
                check(h, lights(level).keySet().stream().noneMatch(lit::containsKey), "no pool of this run is left");
                h.succeed();
            });
        });
    }

    private static void onlyAir(GameTestHelper h) {
        var level = h.getLevel();
        var at = origin(h).add(0, 0, 0);
        FxEffects.play(level, ICE, at, 0, 0, null);
        h.runAfterDelay(12, () -> {
            var spots = lights(level).keySet();
            check(h, !spots.isEmpty(), "first run lit");
            FxLights.clear(level);
            for (var pos : spots) level.setBlock(pos, Blocks.GLASS.defaultBlockState(), 3);
            FxEffects.play(level, ICE, at, 0, 0, null);
            h.runAfterDelay(12, () -> {
                for (var pos : spots) check(h, level.getBlockState(pos).is(Blocks.GLASS), "a solid block is never replaced by light at " + pos);
                check(h, lights(level).keySet().stream().noneMatch(spots::contains), "no pool recorded where a block stands");
                for (var pos : spots) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                FxLights.clear(level);
                h.succeed();
            });
        });
    }

    private static void unload(GameTestHelper h) {
        var level = h.getLevel();
        FxEffects.play(level, ICE, origin(h), 0, 0, null);
        h.runAfterDelay(12, () -> {
            var lit = lights(level);
            check(h, !lit.isEmpty(), "lit before the unload");
            var chunks = lit.keySet().stream().map(p -> level.getChunk(p)).distinct().toList();
            for (var c : chunks) FxLights.unloadChunk(level, c);
            for (var pos : lit.keySet()) check(h, level.getBlockState(pos).isAir(), "chunk unload took the light out at " + pos);
            check(h, lights(level).keySet().stream().noneMatch(lit::containsKey), "the unloaded pools are forgotten");
            check(h, chunks.stream().noneMatch(c -> c.isLightCorrect()), "the chunk is saved for a relight (no ghost light)");
            chunks.forEach(c -> c.setLightCorrect(true));
            // the run is still going in a loaded chunk, so the next tick lights it again; level clear (server stop) removes all
            h.runAfterDelay(2, () -> {
                var again = lights(level);
                check(h, !again.isEmpty(), "a run still playing lights its loaded chunk again");
                FxLights.clear(level);
                for (var pos : again.keySet()) check(h, level.getBlockState(pos).isAir(), "server stop / level unload removes the light at " + pos);
                check(h, FxLights.running(level) == 0 && lights(level).isEmpty(), "no run or light left after the clear");
                h.succeed();
            });
        });
    }

    /** Winter, Wind, Magic, Winter resolves to the chant, and no other chant (Eidolon's create_water, frost_touch...) reads those signs. */
    private static void frostResolves(GameTestHelper h) {
        var wind = elucent.eidolon.registries.Signs.find(new ResourceLocation("eu_examples:wind"));
        check(h, wind != null, "the example sign eu_examples:wind is registered");
        var winter = elucent.eidolon.registries.Signs.WINTER_SIGN;
        var seq = new elucent.eidolon.api.spells.SignSequence(winter, wind, elucent.eidolon.registries.Signs.MAGIC_SIGN, winter);
        var spell = elucent.eidolon.registries.Spells.find(seq, h.getLevel());
        check(h, spell != null && spell.getRegistryName().toString().equals(WINTER_WAVE), "the four signs resolve to " + WINTER_WAVE + ", got " + (spell == null ? null : spell.getRegistryName()));
        for (var other : elucent.eidolon.registries.Spells.getSpellMap().values()) {
            if (other == spell) continue;
            boolean clash;
            try {
                clash = other.matches(seq);
            } catch (RuntimeException e) {
                clash = false;
            }
            check(h, !clash, other.getRegistryName() + " does not read Winter Wave's signs");
        }
        var cw = elucent.eidolon.registries.Spells.find(new ResourceLocation("eidolon:create_water"));
        check(h, cw != null && elucent.eidolon.registries.Spells.find(new elucent.eidolon.api.spells.SignSequence(winter, winter,
                elucent.eidolon.registries.Signs.FLAME_SIGN, elucent.eidolon.registries.Signs.FLAME_SIGN), h.getLevel()) == cw, "create_water still resolves from its own signs");
        h.succeed();
    }

    private static net.minecraft.world.entity.animal.Pig pig(GameTestHelper h, double x, double z) {
        var pig = h.spawn(net.minecraft.world.entity.EntityType.PIG, new Vec3(x, 1, z));
        pig.setNoAi(true);
        pig.setInvulnerable(false);
        return pig;
    }

    /**
     * A pig 3 blocks ahead stops the ice: fxRay gives the hit, the sequence and the damage spawns are cut there (no ice
     * past 3.5 blocks), the real chant freezes the pig and Slows it II, and a pig behind it is untouched. Light is gone after.
     */
    private static void frostStops(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(1, 1, 4));
        p.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0);     // yaw -90 faces +X
        p.setYRot(-90);
        level.getChunkSource().move(p);      // a test player never ticks: track the chunks around its new place, as a move would
        var front = pig(h, 4.5, 4.5);
        var behind = pig(h, 6.5, 4.5);
        try {
            double length = FxEffects.ray(p, 7);
            check(h, length > 2.2 && length < 2.8, "the ray stops on the near side of the pig 3 blocks out, got " + length);
            var def = FxEffects.DEFS.get(new ResourceLocation(WINTER_WAVE));
            var entry = def.sequence().lengthEntry((float) length);
            check(h, entry != null && entry.length() <= length && entry.length() > length - 0.25f, "the length table picks the entry at or below the hit: " + (entry == null ? null : entry.length()));
            var seq = FxEffects.cut(def.sequence(), (float) length, 1);
            check(h, seq == entry.seq(), "the server plays that entry's anchors");
            for (var e : seq.anchors.entrySet()) {
                if (e.getValue() instanceof List<?> row) for (Object o : row) {
                    var en = (com.bluelotuscoding.eidolonunchained.fx.FxSequence.Entry) o;
                    check(h, en.p()[2] <= 3.5f * 16, "no " + e.getKey() + " entry past 3.5 blocks: " + en.p()[2] / 16);
                }
            }
            check(h, seq.anchors.get("impact") instanceof List<?> imp && !imp.isEmpty()
                    && Math.abs(((com.bluelotuscoding.eidolonunchained.fx.FxSequence.Entry) imp.get(0)).p()[2] - entry.length() * 16) < 1e-3, "the impact sits on the hit");
            check(h, entry.slots() < def.sequence().lengthEntry(7).slots(), "fewer spike slots than the full 7 blocks: " + entry.slots());
            for (var s : entry.damage()) check(h, (s.z() + s.radius()) <= 3.5f * 16, "a kept spike's damage reaches no further than 3.5 blocks: " + (s.z() + s.radius()) / 16);
            EUGameTests.outbound(p);
            var spell = (com.bluelotuscoding.eidolonunchained.api.ScriptedSpell) elucent.eidolon.registries.Spells.find(new ResourceLocation(WINTER_WAVE));
            spell.cast(level, p.blockPosition(), p);
            FxPlayPacket sent = null;
            for (Object m : EUGameTests.outbound(p)) {
                if (!(m instanceof ClientboundCustomPayloadPacket c) || !EU_CHANNEL.equals(c.getIdentifier())) continue;
                var buf = new FriendlyByteBuf(c.getData().copy());
                try {
                    if (buf.readUnsignedByte() == FX_PLAY_ID) sent = FxPlayPacket.decode(buf);
                } finally {
                    buf.release();
                }
            }
            check(h, sent != null && Math.abs(sent.length() - length) < 1e-3 && sent.yaw() == -90, "the chant plays the effect with the hit as length: " + sent);
            float frontHp = front.getHealth(), behindHp = behind.getHealth();
            h.runAfterDelay(30, () -> {
                check(h, front.getHealth() < frontHp, "the pig in the way is frozen: " + frontHp + " -> " + front.getHealth());
                var slow = front.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
                check(h, slow != null && slow.getAmplifier() == 1, "and slowed II: " + slow);
                check(h, behind.getHealth() == behindHp && !behind.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "the pig behind it is untouched");
                check(h, p.getHealth() == p.getMaxHealth(), "the caster is never hit");
                h.runAfterDelay(30, () -> {
                    check(h, lights(level).isEmpty() && FxLights.running(level) == 0, "no light left after the cast: " + lights(level));
                    front.discard();
                    behind.discard();
                    leave(p);
                    h.succeed();
                });
            });
        } catch (RuntimeException e) {
            leave(p);
            throw e;
        }
    }

    /**
     * Effect-logic 3.11, stop at the first hit and hit it: for every hit distance from 1 to 7 blocks (0.05 steps, between
     * the table's entries too) a damage spawn reaches the hit; then the real chant at a husk as far out as the codex page's target (a husk: the
     * dummy never loses health) freezes it and Slows it II.
     */
    private static void frostFreezesBlocker(GameTestHelper h) {
        var def = FxEffects.DEFS.get(new ResourceLocation(WINTER_WAVE));
        for (int i = 0; i <= 120; i++) {
            double hit = 1 + i * 0.05;
            boolean reaches = false;
            for (var s : FxEffects.hitSpawns(def, hit, 1)) reaches |= s.z() + s.radius() >= hit * 16 - 1e-3 && s.z() - s.radius() <= hit * 16;
            check(h, reaches, "a damage spawn reaches a hit " + hit + " blocks out");
        }
        var p = player(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(1, 1, 4));
        p.teleportTo(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -90, 0);     // yaw -90 faces +X
        p.setYRot(-90);
        level.getChunkSource().move(p);
        var husk = net.minecraft.world.entity.EntityType.HUSK.create(level);
        husk.setNoAi(true);
        husk.moveTo(p.getX() + com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.TARGET, p.getY(), p.getZ(), 90, 0);
        level.addFreshEntity(husk);
        try {
            double length = FxEffects.ray(p, 7);
            double face = com.bluelotuscoding.eidolonunchained.fx.ChantTimeline.TARGET - husk.getBbWidth() / 2;
            check(h, Math.abs(length - face) < 0.05, "the ray stops on the husk's face " + face + " blocks out, got " + length);
            float hp = husk.getHealth();
            ((com.bluelotuscoding.eidolonunchained.api.ScriptedSpell) elucent.eidolon.registries.Spells.find(new ResourceLocation(WINTER_WAVE))).cast(level, p.blockPosition(), p);
            h.runAfterDelay(40, () -> {
                check(h, husk.getHealth() < hp, "the husk that stopped the ice is frozen: " + hp + " -> " + husk.getHealth());
                var slow = husk.getEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN);
                check(h, slow != null && slow.getAmplifier() == 1, "and slowed II: " + slow);
                husk.discard();
                leave(p);
                h.succeed();
            });
        } catch (RuntimeException e) {
            husk.discard();
            leave(p);
            throw e;
        }
    }

    /** call_storm's damage.json "fire": 4: fxHits sets what the strike hits on fire for 4 s (the codex page burns its target from the same data). */
    private static void damageFire(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(2, 1, 2));
        var husk = net.minecraft.world.entity.EntityType.HUSK.create(level);
        husk.setNoAi(true);
        husk.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        level.addFreshEntity(husk);
        var spawns = FxEffects.hitSpawns(FxEffects.DEFS.get(new ResourceLocation("eu_examples:call_storm")), -1, 1);
        check(h, !spawns.isEmpty() && spawns.get(0).fire() == 4, "the storm's strike carries 4 s of fire: " + spawns);
        int[] hits = {0};
        FxEffects.hits(level, "eu_examples:call_storm", null, husk.position(), 0, Map.of(), e -> hits[0]++);
        h.runAfterDelay(5, () -> {
            check(h, hits[0] == 1, "the strike hit the husk once: " + hits[0]);
            check(h, husk.isOnFire() && husk.getRemainingFireTicks() > 60, "and set it on fire: " + husk.getRemainingFireTicks());
            husk.discard();
            h.succeed();
        });
    }

    /**
     * The real chant facing 0, 90, 180 and 270: the packet carries the caster's yaw, every row anchor of the played
     * sequence lies ahead along the caster's look (positive dot, under half a block to the side), and the light the
     * server places is ahead of the caster too.
     */
    private static void frostAims(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(1, 1, 1));
        aim(h, p, level, new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5), new int[]{0, 90, 180, 270}, 0);
    }

    private static void aim(GameTestHelper h, net.minecraft.server.level.ServerPlayer p, ServerLevel level, Vec3 at, int[] yaws, int k) {
        if (k == yaws.length) {
            leave(p);
            h.succeed();
            return;
        }
        int yaw = yaws[k];
        try {
            p.teleportTo(level, at.x, at.y, at.z, yaw, 0);
            p.setYRot(yaw);
            level.getChunkSource().move(p);
            Vec3 look = p.getLookAngle();
            EUGameTests.outbound(p);
            ((com.bluelotuscoding.eidolonunchained.api.ScriptedSpell) elucent.eidolon.registries.Spells.find(new ResourceLocation(WINTER_WAVE))).cast(level, p.blockPosition(), p);
            FxPlayPacket sent = null;
            for (Object m : EUGameTests.outbound(p)) {
                if (!(m instanceof ClientboundCustomPayloadPacket c) || !EU_CHANNEL.equals(c.getIdentifier())) continue;
                var buf = new FriendlyByteBuf(c.getData().copy());
                try {
                    if (buf.readUnsignedByte() == FX_PLAY_ID) sent = FxPlayPacket.decode(buf);
                } finally {
                    buf.release();
                }
            }
            check(h, sent != null && Math.abs(net.minecraft.util.Mth.wrapDegrees(sent.yaw() - yaw)) < 1e-3, "yaw " + yaw + ": the packet carries the caster's yaw: " + sent);
            var seq = FxEffects.cut(FxEffects.DEFS.get(new ResourceLocation(WINTER_WAVE)).sequence(), sent.length(), sent.scale());
            var turn = FxEffects.turn(sent.yaw(), sent.pitch(), sent.scale());
            int n = 0;
            for (var e : seq.anchors.entrySet()) {
                if (!(e.getValue() instanceof List<?> row) || e.getKey().equals("front")) continue;   // the front starts at the hand, beside the caster
                for (Object o : row) {
                    float[] q = ((com.bluelotuscoding.eidolonunchained.fx.FxSequence.Entry) o).p();
                    var w = turn.transformPosition(new org.joml.Vector3f(q[0], q[1], q[2]));
                    double along = w.x * look.x + w.z * look.z, side = Math.abs(w.x * look.z - w.z * look.x);
                    check(h, along > 0 && side < 0.5, "yaw " + yaw + ": " + e.getKey() + " lies ahead along the look (" + along + " along, " + side + " aside)");
                    n++;
                }
            }
            check(h, n > 10, "yaw " + yaw + ": row anchors checked: " + n);
        } catch (RuntimeException e) {
            leave(p);
            throw e;
        }
        h.runAfterDelay(12 + com.bluelotuscoding.eidolonunchained.fx.FxBall.castDelay(new ResourceLocation(WINTER_WAVE)), () -> {   // the light starts with the effect (castDelay)
            var ls = lights(level);
            check(h, !ls.isEmpty(), "yaw " + yaw + ": the cast placed its light");
            Vec3 look = new Vec3(-Math.sin(Math.toRadians(yaw)), 0, Math.cos(Math.toRadians(yaw)));
            for (var b : ls.keySet()) {
                double along = (b.getX() + 0.5 - at.x) * look.x + (b.getZ() + 0.5 - at.z) * look.z;
                check(h, along > 0.5, "yaw " + yaw + ": light " + b.toShortString() + " is ahead of the caster (" + along + ")");
            }
            h.runAfterDelay(25, () -> aim(h, p, level, at, yaws, k + 1));
        });
    }

    /** Damage lands only inside a spike's radius, once per entity per cast however many spikes cover it. */
    private static void frostRadius(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(1, 1, 4));
        var origin = new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        var spawns = FxEffects.DEFS.get(new ResourceLocation(WINTER_WAVE)).spawns();
        check(h, spawns.size() >= 6, "damage.json read: " + spawns.size() + " spawns");
        // yaw -90: model +Z is world +X, model +X (the caster's left) is world -Z
        var on = pig(h, 1.5 + 4.2, 4.5);              // on the row 4.2 blocks out, where several spikes overlap
        var aside = pig(h, 1.5 + 4.2, 4.5 + 2.5);     // 2.5 blocks to the side: outside every radius
        Map<net.minecraft.world.entity.Entity, Integer> hits = new HashMap<>();
        FxEffects.hits(level, WINTER_WAVE, null, origin, -90, null, e -> hits.merge(e, 1, Integer::sum));
        h.runAfterDelay(30, () -> {
            check(h, hits.getOrDefault(on, 0) == 1, "the pig on the row is hit exactly once, got " + hits.getOrDefault(on, 0));
            check(h, !hits.containsKey(aside), "the pig beside the row is never hit");
            on.discard();
            aside.discard();
            h.succeed();
        });
    }

    /**
     * The chant ball grows one eased step per sign: no ball before the first sign, each step starts at the last sign's
     * size and settles on its own (pulse at rest on whole periods), eases out (past the midpoint at half the step), the
     * sizes rise sign by sign, and more signs than steps keep the last size.
     */
    private static void ballSizes(GameTestHelper h) {
        var ball = FxEffects.DEFS.get(new ResourceLocation(WINTER_WAVE)).ball();
        check(h, ball != null, "the frost effect declares its ball (fx.js .ball)");
        if (ball == null) { h.succeed(); return; }
        float[] s = ball.sizes();
        check(h, s.length == 4, "four steps, one per sign: " + java.util.Arrays.toString(s));
        check(h, ball.size(0, 5) == 0, "no ball before the first sign");
        float period = ball.pulsePeriod();
        for (int n = 1; n <= 4; n++) {
            float prev = n == 1 ? 0 : s[n - 2], settled = ball.size(n, period * 2), half = ball.size(n, ball.ease() / 2);
            check(h, Math.abs(ball.size(n, 0) - prev) < 1e-4, n + " signs: the step starts at the last size (" + prev + "): " + ball.size(n, 0));
            check(h, Math.abs(settled - s[n - 1]) < 1e-3, n + " signs: settles on " + s[n - 1] + ": " + settled);
            float base = half / (1 + ball.pulseAmp() * (float) Math.sin(ball.ease() / 2 * 2 * Math.PI / period));
            check(h, base > prev + (s[n - 1] - prev) * 0.5f, n + " signs: eases out (past the midpoint at half the step): " + base);
            if (n > 1) check(h, s[n - 1] > s[n - 2] * 1.15f, n + " signs: bigger than " + (n - 1) + " by a step that reads: " + s[n - 2] + " -> " + s[n - 1]);
            float max = 0, min = Float.MAX_VALUE;
            for (int k = 0; k < 24; k++) { float v = ball.size(n, period * 2 + k * period / 24); max = Math.max(max, v); min = Math.min(min, v); }
            check(h, max / s[n - 1] - 1 <= ball.pulseAmp() + 1e-3 && max > min, n + " signs: a soft pulse (" + min + " .. " + max + ")");
        }
        check(h, Math.abs(ball.size(6, period * 2) - s[3]) < 1e-3, "more signs keep the last size");
        h.succeed();
    }

    /**
     * Release to dip: the cast animation's release event (its Bedrock timeline, read from the same Player Animator file
     * on this server without Player Animator) is mid-sweep at tick 4; the ball's flight lands it on the dip point a block
     * ahead within 1 tick of the effect's dip row (K18), the dip lies within half a block of the ice row's first spike
     * and of the dip anchor, and no spike's damage lands before the ball does.
     */
    private static void releaseToDip(GameTestHelper h) {
        var spell = elucent.eidolon.registries.Spells.find(new ResourceLocation(WINTER_WAVE));
        var def = FxEffects.DEFS.get(new ResourceLocation(WINTER_WAVE));
        var ball = def.ball();
        String cast = com.bluelotuscoding.eidolonunchained.api.ScriptedSpell.animation(spell, true);
        int release = com.bluelotuscoding.eidolonunchained.fx.FxBall.releaseTick(cast);
        check(h, release == 4, "the release event is mid-sweep at tick 4 (0.2 s): " + release);
        check(h, com.bluelotuscoding.eidolonunchained.fx.FxBall.releaseTick("eu_examples:winter_wave_chant") == 0, "the chant loop has no release");
        int flight = ball.flightTicks();
        check(h, flight >= 2 && flight <= 5, "the ball flies 2-5 ticks: " + flight);
        float dipTick = com.bluelotuscoding.eidolonunchained.fx.FxBall.dipTick(def.sequence());
        int delay = com.bluelotuscoding.eidolonunchained.fx.FxBall.castDelay(new ResourceLocation(WINTER_WAVE));
        float landed = release + flight, rowStarts = delay + dipTick;
        check(h, Math.abs(landed - rowStarts) <= 1, "the dip row starts within 1 tick of the ball landing: ball " + landed + ", row " + rowStarts + " (delay " + delay + ")");
        check(h, ball.dip() >= 1 && ball.dip() <= 1.5f, "the ball dips 1-1.5 blocks ahead: " + ball.dip());
        var dip = (com.bluelotuscoding.eidolonunchained.fx.FxSequence.Entry) ((List<?>) def.sequence().anchors.get("dip")).get(0);
        check(h, Math.abs(dip.p()[2] / 16 - ball.dip()) <= 0.5f, "the effect's dip burst sits where the ball lands: " + dip.p()[2] / 16);
        var first = def.spawns().get(0);
        check(h, Math.abs(first.z() / 16 - ball.dip()) <= 0.5f, "the ice row starts within half a block of the dip: " + first.z() / 16);
        for (var s : def.spawns()) check(h, delay + s.tick() >= landed, "spike at " + s.z() / 16 + " blocks strikes after the ball lands: " + (delay + s.tick()));
        h.succeed();
    }
}