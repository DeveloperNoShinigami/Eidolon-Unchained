package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.dialogue.Dialogue;
import com.bluelotuscoding.eidolonunchained.effigy.Effigies;
import com.bluelotuscoding.eidolonunchained.effigy.ScriptedEffigyBlock;
import com.bluelotuscoding.eidolonunchained.effigy.ScriptedEffigyTile;
import com.bluelotuscoding.eidolonunchained.patron.Callings;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import elucent.eidolon.api.altar.AltarInfo;
import elucent.eidolon.api.spells.SignSequence;
import elucent.eidolon.capability.IReputation;
import elucent.eidolon.common.block.EffigyBlock;
import elucent.eidolon.common.block.HorizontalBlockBase;
import elucent.eidolon.common.deity.Deities;
import elucent.eidolon.common.spell.PrayerSpell;
import elucent.eidolon.common.tile.CenserTileEntity;
import elucent.eidolon.common.tile.EffigyTileEntity;
import elucent.eidolon.common.tile.GobletTileEntity;
import elucent.eidolon.registries.Registry;
import elucent.eidolon.registries.Signs;
import elucent.eidolon.registries.Spells;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.rl;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.told;

/**
 * In-game proofs of scripted effigies ({@code 'eidolonunchained:effigy'}, the example pack's {@code effigies.js}): they are
 * real Eidolon effigy tiles, so prayer, sacrifice and incense work at them exactly as at Eidolon's unholy effigy; a
 * {@code .deity} effigy refuses other gods; an altar's pieces count. Each test has its own batch (an effigy reaches 4
 * blocks, so tests must not share ground) and its own real players (a prayer's cooldown is per player).
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class EffigyGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation PLAIN = rl("eu_examples:plain_effigy");
    private static final ResourceLocation APOSTLE_EFFIGY = rl("eu_examples:apostle_effigy");
    private static final ResourceLocation GEO_EFFIGY = rl("eu_examples:placeholder_effigy");
    private static final ResourceLocation APOSTLE = rl("eu_examples:apostle_of_the_soul_deity");
    private static final ResourceLocation DARK = Deities.DARK_DEITY.getId();
    private static final ResourceLocation LIGHT = Deities.LIGHT_DEITY.getId();
    private static final BlockPos ALTAR = new BlockPos(4, 1, 4);
    private static final BlockPos AT = ALTAR.above();

    public EffigyGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("a", "effigy.block_type", EffigyGameTests::blockType));
        t.add(test("b", "effigy.nearest_and_deity_helpers", EffigyGameTests::helpers));
        t.add(test("c", "effigy.prayer_works", EffigyGameTests::prayerWorks));
        t.add(test("d", "effigy.deity_restriction", EffigyGameTests::deityRestriction));
        t.add(test("e", "effigy.sacrifice_works", EffigyGameTests::sacrificeWorks));
        t.add(test("f", "effigy.altar_entry_counts", EffigyGameTests::altarCounts));
        t.add(test("g", "effigy.incense", EffigyGameTests::incense));
        t.add(test("h", "effigy.presence_cycle", 500, EffigyGameTests::presenceCycle));
        t.add(test("i", "effigy.presence_sync_and_save", EffigyGameTests::presenceSync));
        t.add(test("j", "effigy.presence_per_god_and_without_model", EffigyGameTests::presencePerGod));
        t.add(test("k", "effigy.prayer_wakes", EffigyGameTests::prayerWakes));
        t.add(test("l", "effigy.two_listeners", 300, EffigyGameTests::twoListeners));
        t.add(test("m", "effigy.other_god_conversation_does_not_keep_lit", 250, EffigyGameTests::otherGod));
        t.add(test("n", "effigy.prayer_wakes_only_the_prayed_at_effigy", EffigyGameTests::prayerWakesOnlyThatOne));
        t.add(test("s", "effigy.anchored_line_far_or_other_dimension", EffigyGameTests::anchorGone));
        t.add(test("q", "effigy.two_gods_lines", 150, EffigyGameTests::twoGodsLines));
        t.add(test("r", "effigy.two_gods_conversations", 400, EffigyGameTests::twoGodsConversations));
        t.add(test("o", "effigy.old_wake_does_not_puff", EffigyGameTests::oldWake));
        t.add(test("p", "effigy.example_animations_parse", EffigyGameTests::animationsParse));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String batch, String name, Consumer<GameTestHelper> fn) {
        return test(batch, name, 100, fn);
    }

    private static TestFunction test(String batch, String name, int ticks, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_effigy_" + batch, EidolonUnchained.MOD_ID + "." + name, STRUCTURE, ticks, 0, true, fn);
    }

    // ---- helpers ----

    private static Block block(ResourceLocation id) {
        return ForgeRegistries.BLOCKS.getValue(id);
    }

    /** An altar with an effigy standing on it (the effigy at AT unless another spot is given). */
    private static BlockPos effigy(GameTestHelper h, Block effigy, BlockPos at) {
        h.setBlock(at.below(), Registry.STONE_ALTAR.get());
        h.setBlock(at, effigy.defaultBlockState().setValue(HorizontalBlockBase.HORIZONTAL_FACING, Direction.NORTH));
        return h.absolutePos(at);
    }

    private static double rep(GameTestHelper h, ServerPlayer p, ResourceLocation deity) {
        return h.getLevel().getServer().overworld().getCapability(IReputation.INSTANCE).resolve().get().getReputation(p, deity);
    }

    /** Reputation is locked until the player follows the god (Eidolon's own gods too, by default), so pledge first. */
    private static void setRep(GameTestHelper h, ServerPlayer p, ResourceLocation deity, double value) {
        Patrons.setReputation(p, deity, value);
    }

    /** The effigy's refusal line (the server has the mod's language file, so the key arrives as its English text). */
    private static boolean isRefusal(String line) {
        return line.contains("eidolonunchained.effigy.other_god") || line.contains(net.minecraft.network.chat.Component.translatable("eidolonunchained.effigy.other_god").getString());
    }

    /** A new real player who follows the god (Eidolon's prayers are only open to a god's followers). */
    private static ServerPlayer follower(GameTestHelper h, ResourceLocation deity) {
        var p = player(h);
        check(h, Patrons.pledge(p, deity) == null, "the test player pledged to " + deity);
        return p;
    }

    /** Eidolon's own cast path: canCast (SpellCastEvent.Pre, the mana and reputation checks, the effigy), then cast. */
    private static boolean pray(GameTestHelper h, PrayerSpell spell, ServerPlayer p, BlockPos abs) {
        var signs = new SignSequence();
        if (!spell.canCast(h.getLevel(), abs, p, signs)) return false;
        spell.cast(h.getLevel(), abs, p, signs);
        return true;
    }

    // ---- the block type ----

    private static void blockType(GameTestHelper h) {
        for (var id : new ResourceLocation[]{PLAIN, APOSTLE_EFFIGY, GEO_EFFIGY}) {
            var b = block(id);
            check(h, b instanceof ScriptedEffigyBlock && b instanceof EffigyBlock, id + " is registered, an Eidolon EffigyBlock");
            check(h, ForgeRegistries.ITEMS.containsKey(id), id + " has its block item");
        }
        var abs = effigy(h, block(APOSTLE_EFFIGY), AT);
        var be = h.getLevel().getBlockEntity(abs);
        check(h, be instanceof ScriptedEffigyTile && be instanceof EffigyTileEntity, "its block entity is an EffigyTileEntity (the class Eidolon's prayers look for)");
        check(h, be.getType() == ForgeRegistries.BLOCK_ENTITY_TYPES.getValue(APOSTLE_EFFIGY), "the tile reports the block's own type");
        var loaded = BlockEntity.loadStatic(abs, h.getLevel().getBlockState(abs), be.saveWithId());
        check(h, loaded instanceof ScriptedEffigyTile, "a saved effigy loads back as the scripted tile, got " + loaded);
        check(h, h.getLevel().getBlockState(abs).getLightEmission() == 6, ".lightLevel(0.4) = emission 6, got " + h.getLevel().getBlockState(abs).getLightEmission());
        check(h, !h.getLevel().getBlockState(abs).getValue(BlockStateProperties.WATERLOGGED), "not waterlogged by default");
        // .box(2,0,4,10,16,12) faces north and turns with the block
        var north = h.getLevel().getBlockState(abs).getShape(h.getLevel(), abs).bounds();
        check(h, near(north.minX, .125) && near(north.maxX, .625) && near(north.minZ, .25) && near(north.maxZ, .75), "north shape " + north);
        h.setBlock(AT, block(APOSTLE_EFFIGY).defaultBlockState().setValue(HorizontalBlockBase.HORIZONTAL_FACING, Direction.EAST));
        var east = h.getLevel().getBlockState(abs).getShape(h.getLevel(), abs).bounds();
        check(h, near(east.minX, .25) && near(east.maxX, .75) && near(east.minZ, .125) && near(east.maxZ, .625), "east shape " + east);
        // no .box: the unholy effigy's column
        effigy(h, block(PLAIN), AT);
        var column = h.getLevel().getBlockState(abs).getShape(h.getLevel(), abs).bounds();
        check(h, near(column.minX, .25) && near(column.maxX, .75) && near(column.maxY, 1), "default shape is the unholy effigy's column, got " + column);
        check(h, h.getLevel().getBlockState(abs).getLightEmission() == 0, "no light by default");
        h.succeed();
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-9;
    }

    // ---- the helper the dialogue system calls ----

    private static void helpers(GameTestHelper h) {
        var near = effigy(h, block(PLAIN), AT);
        var far = effigy(h, block(APOSTLE_EFFIGY), new BlockPos(6, 2, 4));      // 2 blocks from the first
        var here = h.absolutePos(new BlockPos(4, 2, 5));
        check(h, Effigies.nearestEffigy(h.getLevel(), here) != null && Effigies.nearestEffigy(h.getLevel(), here).getBlockPos().equals(near), "the nearest of two effigies");
        check(h, Effigies.nearestEffigy(h.getLevel(), h.absolutePos(new BlockPos(7, 2, 5))).getBlockPos().equals(far), "and from the other side");
        check(h, Effigies.nearestEffigy(h.getLevel(), h.absolutePos(new BlockPos(4, 2, 12))) == null, "none beyond 4 blocks");
        var nearTile = (EffigyTileEntity) h.getLevel().getBlockEntity(near);
        var farTile = (EffigyTileEntity) h.getLevel().getBlockEntity(far);
        check(h, Effigies.deityOf(nearTile) == null && Effigies.accepts(nearTile, DARK) && Effigies.accepts(nearTile, APOSTLE), "an effigy without .deity hears any god");
        check(h, APOSTLE.equals(Effigies.deityOf(farTile)) && Effigies.accepts(farTile, APOSTLE) && !Effigies.accepts(farTile, DARK), ".deity: only that god");
        h.setBlock(AT, Registry.ELDER_EFFIGY.get().defaultBlockState());
        check(h, Effigies.deityOf((EffigyTileEntity) h.getLevel().getBlockEntity(near)) == null, "Eidolon's own effigy has no restriction");
        h.succeed();
    }

    // ---- prayer ----

    private static void prayerWorks(GameTestHelper h) {
        var stonePlayer = follower(h, DARK);
        var scriptedPlayer = follower(h, DARK);
        try {
            // Eidolon's unholy effigy as the baseline
            var abs = effigy(h, Registry.ELDER_EFFIGY.get(), AT);
            double before = rep(h, stonePlayer, DARK);
            check(h, pray(h, (PrayerSpell) Spells.DARK_PRAYER, stonePlayer, abs), "the Dark prayer works at Eidolon's own effigy");
            double stoneGain = rep(h, stonePlayer, DARK) - before;
            check(h, stoneGain > 0, "and gives reputation, got " + stoneGain);
            // the scripted effigy in its place: same prayer, same result
            abs = effigy(h, block(PLAIN), AT);
            before = rep(h, scriptedPlayer, DARK);
            check(h, pray(h, (PrayerSpell) Spells.DARK_PRAYER, scriptedPlayer, abs), "the Dark prayer works at a scripted effigy without .deity");
            check(h, near(rep(h, scriptedPlayer, DARK) - before, stoneGain), "the same reputation as at Eidolon's effigy: " + (rep(h, scriptedPlayer, DARK) - before) + " vs " + stoneGain);
            check(h, !pray(h, (PrayerSpell) Spells.DARK_PRAYER, scriptedPlayer, abs), "the prayer cooldown holds at the scripted effigy too");
            // another god's prayer at the same effigy (no .deity: any god) works for another player
            var light = follower(h, LIGHT);
            try {
                check(h, pray(h, (PrayerSpell) Spells.LIGHT_PRAYER, light, abs) && rep(h, light, LIGHT) > 0, "an effigy without .deity hears the Light as well");
            } finally {
                leave(light);
            }
            h.succeed();
        } finally {
            leave(stonePlayer);
            leave(scriptedPlayer);
        }
    }

    private static void deityRestriction(GameTestHelper h) {
        var dark = follower(h, DARK);
        var light = follower(h, LIGHT);
        var apostle = follower(h, APOSTLE);
        try {
            var abs = effigy(h, block(APOSTLE_EFFIGY), AT);
            told(dark);
            check(h, !pray(h, (PrayerSpell) Spells.DARK_PRAYER, dark, abs), "the Dark's prayer is refused at the Apostle's effigy");
            check(h, told(dark).stream().anyMatch(EffigyGameTests::isRefusal), "with the effigy's action-bar line");
            check(h, rep(h, dark, DARK) == 0, "and no reputation");
            told(light);
            check(h, !pray(h, (PrayerSpell) Spells.LIGHT_PRAYER, light, abs), "the Light's too");
            check(h, told(light).stream().anyMatch(EffigyGameTests::isRefusal), "with the same line");
            // the Apostle's own prayer counts (a prayer for his god, built the way scripts build them)
            var prayer = new PrayerSpell(rl("eu_examples:effigy_test_prayer"), Deities.find(APOSTLE), 1, 0.25, Signs.SOUL_SIGN);
            check(h, pray(h, prayer, apostle, abs), "the Apostle's prayer works at his effigy");
            check(h, rep(h, apostle, APOSTLE) > 0, "and gives him reputation, got " + rep(h, apostle, APOSTLE));
            // an effigy bound to the Light (the GeckoLib placeholder) hears the Light, not the Dark
            abs = effigy(h, block(GEO_EFFIGY), AT);
            told(dark);
            check(h, !pray(h, (PrayerSpell) Spells.DARK_PRAYER, dark, abs), "the Dark is refused at the Light's effigy");
            check(h, told(dark).stream().anyMatch(EffigyGameTests::isRefusal), "with the effigy's line there too");
            check(h, pray(h, (PrayerSpell) Spells.LIGHT_PRAYER, light, abs) && rep(h, light, LIGHT) > 0, "the Light's prayer works there");
            h.succeed();
        } finally {
            leave(dark);
            leave(light);
            leave(apostle);
        }
    }

    // ---- sacrifice ----

    private static void sacrificeWorks(GameTestHelper h) {
        var stonePlayer = follower(h, DARK);
        var scriptedPlayer = follower(h, DARK);
        var apostlePlayer = follower(h, DARK);
        try {
            var goblet = new BlockPos(6, 2, 3);
            h.setBlock(goblet, Registry.GOBLET.get());
            var cup = (GobletTileEntity) h.getLevel().getBlockEntity(h.absolutePos(goblet));
            var sacrifice = (PrayerSpell) Spells.DARK_ANIMAL_SACRIFICE;
            // baseline: Eidolon's own effigy
            var abs = effigy(h, Registry.ELDER_EFFIGY.get(), AT);
            setRep(h, stonePlayer, DARK, 3.5);
            cup.setEntityType(EntityType.COW);
            double before = rep(h, stonePlayer, DARK);
            check(h, pray(h, sacrifice, stonePlayer, abs), "the animal sacrifice works at Eidolon's own effigy");
            double stoneGain = rep(h, stonePlayer, DARK) - before;
            check(h, cup.getEntityType() == null && stoneGain > 0, "it emptied the goblet and paid " + stoneGain);
            // a scripted effigy without .deity: the same
            abs = effigy(h, block(PLAIN), AT);
            setRep(h, scriptedPlayer, DARK, 3.5);
            cup.setEntityType(EntityType.COW);
            before = rep(h, scriptedPlayer, DARK);
            check(h, pray(h, sacrifice, scriptedPlayer, abs), "the animal sacrifice works at a scripted effigy");
            check(h, cup.getEntityType() == null, "the goblet is empty");
            check(h, near(rep(h, scriptedPlayer, DARK) - before, stoneGain), "the same reward: " + (rep(h, scriptedPlayer, DARK) - before) + " vs " + stoneGain);
            // the Apostle's effigy refuses the Dark's sacrifice and leaves the goblet filled
            abs = effigy(h, block(APOSTLE_EFFIGY), AT);
            setRep(h, apostlePlayer, DARK, 3.5);
            double kept = rep(h, apostlePlayer, DARK);
            cup.setEntityType(EntityType.COW);
            check(h, !pray(h, sacrifice, apostlePlayer, abs), "the Dark's sacrifice is refused at the Apostle's effigy");
            check(h, cup.getEntityType() == EntityType.COW, "the goblet stays filled");
            check(h, rep(h, apostlePlayer, DARK) == kept, "no reputation: " + kept + " -> " + rep(h, apostlePlayer, DARK));
            h.succeed();
        } finally {
            leave(stonePlayer);
            leave(scriptedPlayer);
            leave(apostlePlayer);
        }
    }

    // ---- the altar ----

    private static void altarCounts(GameTestHelper h) {
        var bare = follower(h, DARK);
        var lit = follower(h, DARK);
        try {
            var abs = effigy(h, block(PLAIN), AT);
            var info = AltarInfo.getAltarInfo(h.getLevel(), abs);
            check(h, info.getIcon() == block(PLAIN) && info.getAltar() == Registry.STONE_ALTAR.get(), "the scripted effigy is the altar's icon on a stone altar");
            check(h, info.getPower() == 0, "a bare altar has no power");
            double before = rep(h, bare, DARK);
            check(h, pray(h, (PrayerSpell) Spells.DARK_PRAYER, bare, abs), "prayer on the bare altar");
            double bareGain = rep(h, bare, DARK) - before;
            // a candle (light piece, power 2) on the next altar block
            h.setBlock(ALTAR.east(), Registry.STONE_ALTAR.get());
            h.setBlock(AT.east(), Registry.CANDLE.get());
            info = AltarInfo.getAltarInfo(h.getLevel(), abs);
            check(h, info.getPower() == 2, "the candle on the altar adds power 2 at the effigy, got " + info.getPower());
            before = rep(h, lit, DARK);
            check(h, pray(h, (PrayerSpell) Spells.DARK_PRAYER, lit, abs), "prayer with the candle");
            double litGain = rep(h, lit, DARK) - before;
            check(h, near(litGain - bareGain, 0.25 * 2), "the prayer pays base + 0.25 x power: " + litGain + " vs " + bareGain);
            h.succeed();
        } finally {
            leave(bare);
            leave(lit);
        }
    }

    // ---- prayer incense ----

    private static void incense(GameTestHelper h) {
        var refused = follower(h, LIGHT);
        var plain = follower(h, LIGHT);
        var own = follower(h, LIGHT);
        try {
            var censerRel = new BlockPos(6, 1, 4);
            var censerAbs = h.absolutePos(censerRel);
            h.setBlock(censerRel, Registry.CENSER.get());
            // the Apostle's effigy: the Light's prayer incense is refused (not lit, nothing paid)
            effigy(h, block(APOSTLE_EFFIGY), AT);
            setRep(h, refused, LIGHT, 3.5);
            double kept = rep(h, refused, LIGHT);
            check(h, !light(h, censerAbs, refused), "the prayer incense is refused at the Apostle's effigy");
            check(h, rep(h, refused, LIGHT) == kept, "no reputation: " + kept + " -> " + rep(h, refused, LIGHT));
            // no .deity: it burns and pays, as at Eidolon's
            effigy(h, block(PLAIN), AT);
            setRep(h, plain, LIGHT, 3.5);
            double before = rep(h, plain, LIGHT);
            check(h, light(h, censerAbs, plain), "the prayer incense burns at a scripted effigy without .deity");
            check(h, rep(h, plain, LIGHT) > before, "and pays reputation: " + before + " -> " + rep(h, plain, LIGHT));
            // an effigy bound to the Light accepts it
            effigy(h, block(GEO_EFFIGY), AT);
            setRep(h, own, LIGHT, 3.5);
            before = rep(h, own, LIGHT);
            check(h, light(h, censerAbs, own), "the incense burns at the Light's own effigy");
            check(h, rep(h, own, LIGHT) > before, "and pays: " + before + " -> " + rep(h, own, LIGHT));
            h.succeed();
        } finally {
            leave(refused);
            leave(plain);
            leave(own);
        }
    }

    /** Puts Eidolon's prayer incense in the censer and lights it; whether it burns. A fresh censer each time. */
    private static boolean light(GameTestHelper h, BlockPos censerAbs, ServerPlayer p) {
        // through air: replacing a lit censer with the same block would keep its tile (and its burning incense)
        h.getLevel().setBlockAndUpdate(censerAbs, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(censerAbs, Registry.CENSER.get().defaultBlockState());
        var censer = (CenserTileEntity) h.getLevel().getBlockEntity(censerAbs);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Registry.OFFERING_INCENSE.get()));
        censer.onActivated(censer.getBlockState(), censerAbs, p, InteractionHand.MAIN_HAND);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
        censer.onActivated(censer.getBlockState(), censerAbs, p, InteractionHand.MAIN_HAND);
        return h.getLevel().getBlockState(censerAbs).getValue(BlockStateProperties.LIT);
    }

    // ---- presence: dormant, active, talking ----

    private static ScriptedEffigyTile tile(GameTestHelper h, BlockPos abs) {
        return (ScriptedEffigyTile) h.getLevel().getBlockEntity(abs);
    }

    private static String synced(ScriptedEffigyTile tile) {
        return tile.getUpdateTag().getString("presence");
    }

    private static void presenceCycle(GameTestHelper h) {
        var p = player(h);
        try {
            var abs = effigy(h, block(GEO_EFFIGY), AT);
            var tile = tile(h, abs);
            check(h, tile.presence() == ScriptedEffigyTile.Presence.DORMANT && synced(tile).equals("dormant"), "an effigy is stone until its god is prayed to or speaks");
            check(h, Dialogue.talk(p, LIGHT), "the Light's talk opens at the player's place");
            check(h, tile.presence() == ScriptedEffigyTile.Presence.TALKING && synced(tile).equals("talking"), "talking while the line is delivered, got " + tile.presence());
            h.runAfterDelay(250, () -> {                                      // the line is typed (about a letter a tick), the talk is still open
                try {
                    check(h, tile.presence() == ScriptedEffigyTile.Presence.ACTIVE && synced(tile).equals("active"), "active while the conversation is open, got " + tile.presence());
                    Dialogue.forget(p);                                           // closes it
                    check(h, tile.presence() == ScriptedEffigyTile.Presence.ACTIVE, "and a short tail after it closes");
                } catch (RuntimeException e) {
                    leave(p);
                    throw e;
                }
                h.runAfterDelay(ScriptedEffigyTile.TAIL_TICKS + 20, () -> {
                    try {
                        check(h, tile.presence() == ScriptedEffigyTile.Presence.DORMANT && synced(tile).equals("dormant"), "back to stone after the tail, got " + tile.presence());
                        h.succeed();
                    } finally {
                        leave(p);
                    }
                });
            });
        } catch (RuntimeException e) {
            leave(p);
            throw e;
        }
    }

    /** Two players at one effigy: the second's short line does not end the first's open conversation (and so the effigy's lit state). */
    private static void twoListeners(GameTestHelper h) {
        var first = player(h);
        var second = player(h);
        try {
            var tile = tile(h, effigy(h, block(GEO_EFFIGY), AT));
            check(h, Dialogue.talk(first, LIGHT), "the Light's talk opens for the first player");
            Callings.speak(second, LIGHT, false, Map.of(), List.of(Component.literal("Hm.")));
            h.runAfterDelay(ScriptedEffigyTile.TAIL_TICKS + 40, () -> {
                try {
                    check(h, tile.presence() == ScriptedEffigyTile.Presence.ACTIVE, "still lit: the first player's conversation is open, got " + tile.presence());
                    Dialogue.forget(first);
                } catch (RuntimeException e) {
                    leave(first);
                    leave(second);
                    throw e;
                }
                h.runAfterDelay(ScriptedEffigyTile.TAIL_TICKS + 20, () -> {
                    try {
                        check(h, tile.presence() == ScriptedEffigyTile.Presence.DORMANT, "stone once no listener's conversation is open and the tail ran out, got " + tile.presence());
                        h.succeed();
                    } finally {
                        leave(first);
                        leave(second);
                    }
                });
            });
        } catch (RuntimeException e) {
            leave(first);
            leave(second);
            throw e;
        }
    }

    /** A conversation with another god (here the Dark's talk, held far from the effigy) must not keep the Light's lit effigy lit. */
    private static void otherGod(GameTestHelper h) {
        var p = player(h);
        try {
            var tile = tile(h, effigy(h, block(PLAIN), AT));
            Callings.speak(p, LIGHT, false, Map.of(), List.of(Component.literal("Hm.")));
            check(h, tile.presence() != ScriptedEffigyTile.Presence.DORMANT, "the Light woke it");
            var away = h.absolutePos(new BlockPos(40, 1, 4));
            p.teleportTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
            check(h, Dialogue.talk(p, DARK) && Dialogue.speaker(p).equals(DARK), "the Dark's talk is open, far from the effigy");
            h.runAfterDelay(ScriptedEffigyTile.TAIL_TICKS + 20, () -> {
                try {
                    check(h, tile.presence() == ScriptedEffigyTile.Presence.DORMANT, "the other god's conversation did not keep it lit, got " + tile.presence());
                    h.succeed();
                } finally {
                    Dialogue.forget(p);
                    leave(p);
                }
            });
        } catch (RuntimeException e) {
            Dialogue.forget(p);
            leave(p);
            throw e;
        }
    }

    private static final ResourceLocation HEARER = rl("eidolonunchained:gametest_effigy_hearer");

    /** A god that has a listen line (a prayer kind), so a prayer to it makes it speak, as every example god does. */
    private static PrayerSpell hearerPrayer() {
        var deity = Deities.find(HEARER);
        if (deity == null) {
            deity = new elucent.eidolon.api.deity.Deity(HEARER, 200, 200, 200) {
                @Override
                public void onReputationChange(net.minecraft.world.entity.player.Player player, IReputation rep, double prev, double now) {
                }

                @Override
                public void onReputationUnlock(net.minecraft.world.entity.player.Player player, ResourceLocation lock) {
                }

                @Override
                public void onReputationLock(net.minecraft.world.entity.player.Player player, ResourceLocation lock) {
                }
            };
            Deities.register(deity);
        }
        if (Dialogue.of(HEARER) == null) {
            var d = Dialogue.god(HEARER).listen("The hearer listens").fallback("...").goodbye(List.of("bye"), "Farewell");
            d.prayer("sign").cooldown(0).answer("Heard.");
        }
        return new PrayerSpell(rl("eidolonunchained:gametest_hearer_prayer"), deity, Signs.WICKED_SIGN);
    }

    /** A prayer wakes the effigy prayed at, and the god's own listen line (and answer) keep to it; speech with no prayer still wakes the matching ones nearby. */
    private static void prayerWakesOnlyThatOne(GameTestHelper h) {
        var p = player(h);
        try {
            var abs = effigy(h, block(PLAIN), AT);
            var other = effigy(h, block(PLAIN), new BlockPos(10, 2, 4));              // within 8 blocks of the player, beyond the prayer's 4
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new elucent.eidolon.api.spells.SpellCastEvent.Post(hearerPrayer(), h.getLevel(), abs, p, new SignSequence()));
            check(h, Dialogue.speaker(p) != null && Dialogue.speaker(p).equals(HEARER), "the god listens: its listen line was spoken");
            check(h, tile(h, abs).presence() == ScriptedEffigyTile.Presence.TALKING, "the effigy prayed at is talking, got " + tile(h, abs).presence());
            check(h, tile(h, other).presence() == ScriptedEffigyTile.Presence.DORMANT, "the other one near the player stayed stone while the god spoke, got " + tile(h, other).presence());
            Dialogue.forget(p);
            Callings.speak(p, HEARER, false, Map.of(), List.of(Component.literal("Hm.")));
            check(h, tile(h, other).presence() != ScriptedEffigyTile.Presence.DORMANT, "speech without a prayer wakes the matching effigies within 8 blocks");
            h.succeed();
        } finally {
            Dialogue.forget(p);
            leave(p);
        }
    }

    /** An anchored line spoken after the anchor is gone (its chunk unloaded, or the player in another dimension) wakes nothing and loads no chunk. */
    private static void anchorGone(GameTestHelper h) {
        var p = player(h);
        try {
            var abs = effigy(h, block(PLAIN), AT);
            var level = h.getLevel();
            var far = new BlockPos(3_000_000, 64, 3_000_000);
            var nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
            check(h, !level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "the far chunk is not loaded to begin with");
            Effigies.attendAt(p, LIGHT, net.minecraft.core.GlobalPos.of(level.dimension(), far), 10);
            check(h, !level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "an anchored line at an unloaded chunk loads nothing");
            check(h, tile(h, abs).presence() == ScriptedEffigyTile.Presence.DORMANT, "and wakes nothing");
            if (nether != null) {
                boolean had = nether.hasChunk(abs.getX() >> 4, abs.getZ() >> 4);
                Effigies.attendAt(p, LIGHT, net.minecraft.core.GlobalPos.of(nether.dimension(), abs), 10);
                check(h, nether.hasChunk(abs.getX() >> 4, abs.getZ() >> 4) == had, "an anchor in another dimension loads no chunk there");
                check(h, tile(h, abs).presence() == ScriptedEffigyTile.Presence.DORMANT, "and does not wake the effigy at the same coordinates here");
            }
            Callings.speak(p, LIGHT, false, Map.of(), List.of(Component.literal("Hm.")), net.minecraft.core.GlobalPos.of(level.dimension(), far));
            check(h, tile(h, abs).presence() == ScriptedEffigyTile.Presence.DORMANT && !level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "nor does the speech itself");
            Effigies.attendAt(p, LIGHT, net.minecraft.core.GlobalPos.of(level.dimension(), abs), 10);
            check(h, tile(h, abs).presence() != ScriptedEffigyTile.Presence.DORMANT, "control: the same call at the loaded effigy wakes it");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** Two players, two gods, one effigy for any god: it talks while either line is typed, whichever was spoken last or is shorter. */
    private static void twoGodsLines(GameTestHelper h) {
        var first = player(h);
        var second = player(h);
        try {
            var tile = tile(h, effigy(h, block(PLAIN), AT));
            Callings.speak(first, LIGHT, false, Map.of(), List.of(Component.literal("a line of about forty characters, more or less")));
            Callings.speak(second, DARK, false, Map.of(), List.of(Component.literal("Hm.")));
            h.runAfterDelay(15, () -> {
                try {
                    check(h, tile.presence() == ScriptedEffigyTile.Presence.TALKING, "still talking: the first player's longer line is being typed, got " + tile.presence());
                } catch (RuntimeException e) {
                    leave(first);
                    leave(second);
                    throw e;
                }
                h.runAfterDelay(55, () -> {
                    try {
                        check(h, tile.presence() == ScriptedEffigyTile.Presence.ACTIVE, "both lines done: lit for the tail, got " + tile.presence());
                        h.succeed();
                    } finally {
                        leave(first);
                        leave(second);
                    }
                });
            });
        } catch (RuntimeException e) {
            leave(first);
            leave(second);
            throw e;
        }
    }

    /** Two players in conversation with different gods: the effigy stays lit for the one still talking to their god after the other's ends. */
    private static void twoGodsConversations(GameTestHelper h) {
        var first = player(h);
        var second = player(h);
        try {
            var tile = tile(h, effigy(h, block(PLAIN), AT));
            check(h, Dialogue.talk(first, LIGHT), "the Light's talk opens for the first player");
            check(h, Dialogue.talk(second, DARK), "the Dark's talk opens for the second");
            h.runAfterDelay(20, () -> {
                try {
                    Dialogue.forget(second);                                  // the Dark's conversation ends; the Light's stays open
                } catch (RuntimeException e) {
                    leave(first);
                    leave(second);
                    throw e;
                }
                h.runAfterDelay(250, () -> {
                    try {
                        check(h, tile.presence() == ScriptedEffigyTile.Presence.ACTIVE, "lit: the first player is still talking to the Light, got " + tile.presence());
                        h.succeed();
                    } finally {
                        Dialogue.forget(first);
                        leave(first);
                        leave(second);
                    }
                });
            });
        } catch (RuntimeException e) {
            leave(first);
            leave(second);
            throw e;
        }
    }
    /** A client that loads an effigy which woke long ago does not puff; one that sees it wake now does. */
    private static void oldWake(GameTestHelper h) {
        var p = player(h);
        try {
            var abs = effigy(h, block(GEO_EFFIGY), AT);
            var tile = tile(h, abs);
            Callings.speak(p, LIGHT, false, Map.of(), List.of(Component.literal("Hm.")));
            var state = h.getLevel().getBlockState(abs);
            var live = (ScriptedEffigyTile) ((ScriptedEffigyBlock) block(GEO_EFFIGY)).newBlockEntity(abs, state);
            live.setLevel(h.getLevel());
            live.handleUpdateTag(tile.getUpdateTag());
            check(h, live.takeBurst(), "a wake seen as it happens puffs");
            var old = (ScriptedEffigyTile) ((ScriptedEffigyBlock) block(GEO_EFFIGY)).newBlockEntity(abs, state);
            old.setLevel(h.getLevel());
            var tag = tile.getUpdateTag();
            tag.putLong("woke", h.getLevel().getGameTime() - 200);
            old.handleUpdateTag(tag);
            check(h, old.presence() != ScriptedEffigyTile.Presence.DORMANT && !old.takeBurst(), "an effigy that woke long before the client loaded it does not puff");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    /** Every example animation file parses through GeckoLib's own loader: a bad keyframe (a bare number where [x,y,z] belongs) crashes the game's resource load. */
    private static void animationsParse(GameTestHelper h) {
        var root = java.nio.file.Path.of("").toAbsolutePath();
        while (root != null && !java.nio.file.Files.isDirectory(root.resolve("examples/kubejs/assets"))) root = root.getParent();
        check(h, root != null, "found the project's examples folder above " + java.nio.file.Path.of("").toAbsolutePath());
        int parsed = 0;
        for (var dir : List.of("examples/kubejs/assets", "src/main/resources/assets")) {
            try (var files = java.nio.file.Files.walk(root.resolve(dir))) {
                for (var file : files.filter(f -> f.getFileName().toString().endsWith(".animation.json")).toList()) {
                    try {
                        var json = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(file)).getAsJsonObject();
                        var animations = net.minecraft.util.GsonHelper.getAsJsonObject(json, "animations");
                        var baked = software.bernie.geckolib.util.JsonUtil.GEO_GSON.fromJson(animations, software.bernie.geckolib.loading.object.BakedAnimations.class);
                        check(h, baked != null, file + " baked");
                        parsed++;
                    } catch (Exception e) {
                        throw new IllegalStateException(file + " does not load in GeckoLib: " + e, e);
                    }
                }
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
        }
        check(h, parsed >= 10, "parsed the example and mod animation files, got " + parsed);
        h.succeed();
    }

    private static void presenceSync(GameTestHelper h) {
        var p = player(h);
        try {
            var abs = effigy(h, block(GEO_EFFIGY), AT);
            var tile = tile(h, abs);
            Callings.speak(p, LIGHT, true, Map.of(), List.of(Component.literal("I am here.")));
            var state = h.getLevel().getBlockState(abs);
            // what a viewer who walks up receives (chunk data, block update): the presence, so every viewer sees the same effigy
            var viewer = (ScriptedEffigyTile) ((ScriptedEffigyBlock) block(GEO_EFFIGY)).newBlockEntity(abs, state);
            check(h, viewer.presence() == ScriptedEffigyTile.Presence.DORMANT, "a fresh tile is stone");
            viewer.handleUpdateTag(tile.getUpdateTag());
            check(h, viewer.presence() == ScriptedEffigyTile.Presence.TALKING, "the update tag carries the presence, got " + viewer.presence());
            viewer.setLevel(h.getLevel());
            check(h, viewer.takeBurst() && !viewer.takeBurst(), "the viewer's renderer puffs once when it wakes");
            check(h, tile.getUpdatePacket().getTag().getString("presence").equals("talking"), "the block update packet carries it");
            viewer.handleUpdateTag(new CompoundTag());
            check(h, viewer.presence() == ScriptedEffigyTile.Presence.TALKING, "a sync without a presence (Eidolon's own) leaves it");
            // the presence is not saved: a loaded effigy is stone
            var saved = tile.saveWithId();
            check(h, !saved.contains("presence"), "not in the saved tag");
            var loaded = (ScriptedEffigyTile) BlockEntity.loadStatic(abs, state, saved);
            check(h, loaded.presence() == ScriptedEffigyTile.Presence.DORMANT, "a loaded effigy is stone");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void presencePerGod(GameTestHelper h) {
        var p = player(h);
        try {
            var apostle = effigy(h, block(APOSTLE_EFFIGY), AT);                          // no .geoModel: no clips at all
            var light = effigy(h, block(GEO_EFFIGY), new BlockPos(6, 2, 4));
            Callings.speak(p, APOSTLE, false, Map.of(), List.of());
            check(h, tile(h, apostle).presence() == ScriptedEffigyTile.Presence.DORMANT, "an empty (closing) speech wakes nothing");
            Callings.speak(p, APOSTLE, false, Map.of(), List.of(Component.literal("Kneel.")));
            check(h, tile(h, apostle).presence() == ScriptedEffigyTile.Presence.TALKING, "an effigy without a model still wakes, got " + tile(h, apostle).presence());
            check(h, tile(h, light).presence() == ScriptedEffigyTile.Presence.DORMANT, "another god's effigy stays stone");
            h.runAfterDelay(10, () -> {
                check(h, tile(h, apostle).presence() == ScriptedEffigyTile.Presence.ACTIVE, "the line is over: lit for the tail, got " + tile(h, apostle).presence());
                leave(p);
                h.succeed();
            });
        } catch (RuntimeException e) {
            leave(p);
            throw e;
        }
    }

    private static void prayerWakes(GameTestHelper h) {
        var p = follower(h, DARK);
        try {
            var abs = effigy(h, block(PLAIN), AT);
            check(h, tile(h, abs).presence() == ScriptedEffigyTile.Presence.DORMANT, "stone before the prayer");
            check(h, pray(h, (PrayerSpell) Spells.DARK_PRAYER, p, abs), "the Dark prays at the effigy");
            check(h, tile(h, abs).presence() != ScriptedEffigyTile.Presence.DORMANT, "the effigy woke for the prayer, got " + tile(h, abs).presence());
            h.succeed();
        } finally {
            leave(p);
        }
    }}
