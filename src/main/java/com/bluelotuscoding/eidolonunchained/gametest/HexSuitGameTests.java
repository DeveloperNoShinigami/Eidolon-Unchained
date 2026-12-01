package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeItem;
import com.bluelotuscoding.eidolonunchained.hexsuit.HexFocusBuilder;
import com.bluelotuscoding.eidolonunchained.hexsuit.HexFocusItem;
import com.bluelotuscoding.eidolonunchained.hexsuit.HexSuitPieceBuilder;
import com.bluelotuscoding.eidolonunchained.hexsuit.HexSuitPieceItem;
import com.bluelotuscoding.eidolonunchained.hexsuit.HexSuits;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * In-game proofs of hex suits (D61) against the example pack's Apostle's Bone Armor ({@code apostle_of_the_soul_deity/hex_suit.js},
 * focus: +4 max health, +25% necrotic resistance, fire resistance, speed in spirit form) and the test pack's {@code eu_tests:ash}
 * suit (an {@code .awakenWhen} override). A test player never ticks, so each test drives {@link HexSuits#tick} itself. Each test uses
 * its own player and removes it when done.
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class HexSuitGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation APOSTLE = EUGameTests.rl("eu_examples:apostle_of_the_soul_deity");
    private static final ResourceLocation SUIT = EUGameTests.rl("eu_examples:apostle_bone_armor");
    private static final ResourceLocation ASH = EUGameTests.rl("eu_tests:ash");
    private static final ResourceLocation NECROTIC_RES = EUGameTests.rl("eu_examples:necrotic_resistance");
    private static final String[] SLOTS = {"helmet", "chestplate", "leggings", "boots"};
    private static final EquipmentSlot[] EQUIP = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public HexSuitGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("example_suit_is_complete", HexSuitGameTests::exampleComplete));
        t.add(test("bonus_needs_four_pieces_and_focus", HexSuitGameTests::bonusNeedsEverything));
        t.add(test("focus_in_hand_or_charm_slot", HexSuitGameTests::focusPlaces));
        t.add(test("effects_and_attributes_applied_and_removed", HexSuitGameTests::bonusAppliedAndRemoved));
        t.add(test("weaker_player_potion_under_suit_effect", HexSuitGameTests::weakerPlayerPotion));
        t.add(test("crest_and_spirit_flags", HexSuitGameTests::crestAndSpirit));
        t.add(test("flag_cleared_off_body", HexSuitGameTests::flagOffBody));
        t.add(test("awaken_when_override", HexSuitGameTests::awakenWhen));
        t.add(test("bad_ids_and_incomplete_suits_rejected", HexSuitGameTests::badInput));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_hexsuit", EidolonUnchained.MOD_ID + ".hexsuit." + name, STRUCTURE, 100, 0, true, fn);
    }

    // ---- helpers ----

    private static Item item(GameTestHelper h, String id) {
        var item = ForgeRegistries.ITEMS.getValue(EUGameTests.rl(id));
        EUGameTests.check(h, item != null && item != net.minecraft.world.item.Items.AIR, "item " + id + " is registered");
        return item;
    }

    private static void wear(GameTestHelper h, ServerPlayer p, String prefix, int count) {
        for (int i = 0; i < 4; i++) p.setItemSlot(EQUIP[i], i < count ? new ItemStack(item(h, prefix + SLOTS[i])) : ItemStack.EMPTY);
    }

    private static final String BONE = "eu_examples:apostle_bone_";
    private static final String ASH_ = "eu_tests:ash_";

    private static boolean modified(ServerPlayer p, net.minecraft.world.entity.ai.attributes.Attribute attribute) {
        var inst = p.getAttribute(attribute);
        return inst != null && inst.getModifiers().stream().anyMatch(m -> m.getName().startsWith("Hex suit"));
    }

    private static boolean bonus(ServerPlayer p) {
        return p.getMaxHealth() > 23.9 && modified(p, Attributes.MAX_HEALTH) && p.hasEffect(MobEffects.FIRE_RESISTANCE)
                && modified(p, ForgeRegistries.ATTRIBUTES.getValue(NECROTIC_RES));
    }

    private static boolean noBonus(ServerPlayer p) {
        return p.getMaxHealth() < 20.1 && !modified(p, Attributes.MAX_HEALTH) && !p.hasEffect(MobEffects.FIRE_RESISTANCE)
                && !modified(p, ForgeRegistries.ATTRIBUTES.getValue(NECROTIC_RES));
    }

    private static void follow(GameTestHelper h, ServerPlayer p) {
        var refused = Patrons.pledge(p, APOSTLE);
        EUGameTests.check(h, refused == null, "pledged to the Apostle" + (refused == null ? "" : ": " + refused.getString()));
        Patrons.setReputation(p, APOSTLE, 10);
    }

    private static boolean flagOn(ServerPlayer p, EquipmentSlot slot) {
        return HexSuits.isAwakened(p.getItemBySlot(slot));
    }

    // ---- tests ----

    private static void exampleComplete(GameTestHelper h) {
        var suit = HexSuits.find(SUIT);
        EUGameTests.check(h, suit != null, "the example suit is registered");
        EUGameTests.check(h, HexSuits.problems(suit).isEmpty(), "the example suit is complete, got " + HexSuits.problems(suit));
        EUGameTests.check(h, suit.pieces.size() == 4 && suit.focuses.size() == 1, "four pieces and one focus");
        EUGameTests.check(h, APOSTLE.equals(suit.deity()), "bound to the Apostle of the Soul Deity");
        var set = suit.focus().settings();
        EUGameTests.check(h, set.attributes.size() == 2 && set.effects.size() == 1, "the focus carries 2 attributes and 1 effect");
        EUGameTests.check(h, set.attributes.get(1).operation() == AttributeModifier.Operation.MULTIPLY_TOTAL && set.attributes.get(1).amount() == 0.25, "the second attribute is +25% multiply_total");
        EUGameTests.check(h, set.geoModel != null && set.geoModel.equals(EUGameTests.rl("eu_examples:apostle_bone_armor")), "geoModel is declared");
        EUGameTests.check(h, set.awakenWhen == null, "no awakenWhen override: the default blade trigger");
        for (var s : SLOTS) EUGameTests.check(h, item(h, BONE + s) instanceof HexSuitPieceItem p && p.suit().equals(SUIT), s + " is a piece of the suit");
        EUGameTests.check(h, new ItemStack(item(h, BONE + "focus")).is(TagKey.create(Registries.ITEM, EUGameTests.rl("curios:charm"))), "the focus is tagged curios:charm (it can be worn as a charm)");
        EUGameTests.check(h, HexSuits.find(ASH) != null && HexSuits.problems(HexSuits.find(ASH)).isEmpty(), "the test pack's ash suit is complete too");
        HexSuits.validate();     // throws on any incomplete suit
        h.succeed();
    }

    private static void bonusNeedsEverything(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            var focus = new ItemStack(item(h, BONE + "focus"));
            for (int count = 0; count <= 3; count++) {
                wear(h, p, BONE, count);
                p.setItemInHand(InteractionHand.MAIN_HAND, focus.copy());
                HexSuits.tick(p);
                EUGameTests.check(h, noBonus(p) && !HexSuits.bonusActive(p) && !HexSuits.crestLit(p), count + " of four pieces and the focus: no bonus, no crest");
            }
            wear(h, p, BONE, 4);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            HexSuits.tick(p);
            EUGameTests.check(h, noBonus(p) && !HexSuits.bonusActive(p), "four pieces without the focus: no bonus");
            EUGameTests.check(h, HexSuits.crestLit(p), "four pieces without the focus: the crest still glows");
            p.setItemInHand(InteractionHand.MAIN_HAND, focus.copy());
            HexSuits.tick(p);
            EUGameTests.check(h, HexSuits.bonusActive(p) && bonus(p), "four pieces and the focus: the bonus holds");
            // a piece of another suit breaks the set
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(item(h, ASH_ + "boots")));
            HexSuits.tick(p);
            EUGameTests.check(h, noBonus(p) && !HexSuits.crestLit(p) && HexSuits.worn(p) == null, "three pieces plus another suit's boots: not a set");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void focusPlaces(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            wear(h, p, BONE, 4);
            var focus = new ItemStack(item(h, BONE + "focus"));
            p.setItemInHand(InteractionHand.OFF_HAND, focus.copy());
            HexSuits.tick(p);
            EUGameTests.check(h, bonus(p), "the focus in the off hand counts");
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            HexSuits.tick(p);
            EUGameTests.check(h, noBonus(p), "the focus put away: the bonus is gone");
            p.getInventory().setItem(20, focus.copy());     // carried in the inventory is not enough
            HexSuits.tick(p);
            EUGameTests.check(h, noBonus(p), "the focus only in the inventory: no bonus");
            p.getInventory().setItem(20, ItemStack.EMPTY);
            var stacks = CuriosApi.getCuriosInventory(p).resolve().flatMap(inv -> inv.getStacksHandler("charm"));
            EUGameTests.check(h, stacks.isPresent(), "the player has Eidolon's charm slot");
            stacks.get().getStacks().setStackInSlot(0, focus.copy());
            HexSuits.tick(p);
            EUGameTests.check(h, bonus(p), "the focus equipped in the charm slot counts");
            stacks.get().getStacks().setStackInSlot(0, ItemStack.EMPTY);
            HexSuits.tick(p);
            EUGameTests.check(h, noBonus(p), "the charm taken off: the bonus is gone");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void bonusAppliedAndRemoved(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            wear(h, p, BONE, 4);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item(h, BONE + "focus")));
            HexSuits.tick(p);
            HexSuits.tick(p);
            EUGameTests.check(h, p.getMaxHealth() == 24.0, "max health +4 (once, not stacked by a second tick), got " + p.getMaxHealth());
            var res = p.getAttribute(ForgeRegistries.ATTRIBUTES.getValue(NECROTIC_RES)).getModifiers(AttributeModifier.Operation.MULTIPLY_TOTAL);
            EUGameTests.check(h, res.size() == 1 && res.iterator().next().getAmount() == 0.25, "necrotic resistance +25% multiply_total");
            var fire = p.getEffect(MobEffects.FIRE_RESISTANCE);
            EUGameTests.check(h, fire != null && fire.isAmbient() && !fire.isVisible() && fire.getDuration() > 0, "fire resistance is given, ambient and without particles");
            // another source of the same effect is left alone when the suit goes
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.FIRE_RESISTANCE, 6000, 0));
            p.setHealth(24.0f);
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            HexSuits.tick(p);
            EUGameTests.check(h, p.getMaxHealth() == 20.0 && !modified(p, ForgeRegistries.ATTRIBUTES.getValue(NECROTIC_RES)), "a piece off: attributes removed");
            EUGameTests.check(h, p.getHealth() == 20.0f, "health above the new maximum is clamped, got " + p.getHealth());
            EUGameTests.check(h, p.getEffect(MobEffects.FIRE_RESISTANCE) != null && p.getEffect(MobEffects.FIRE_RESISTANCE).getDuration() > 5000, "a player's own long fire resistance is kept");
            p.removeAllEffects();
            wear(h, p, BONE, 4);
            HexSuits.tick(p);
            EUGameTests.check(h, bonus(p), "the set back: the bonus is back");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            HexSuits.tick(p);
            EUGameTests.check(h, noBonus(p), "focus dropped: attributes and the suit's effect removed");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    /** The suit's effect over a weaker potion of the player's keeps it (hidden) and gives it back; a stronger one is never touched; the suit's own goes at once. */
    private static void weakerPlayerPotion(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            wear(h, p, ASH_, 4);
            var focus = new ItemStack(item(h, "eu_tests:ash_focus"));       // night vision I and jump boost III
            var jump = MobEffects.JUMP;
            p.addEffect(new MobEffectInstance(jump, 6000, 0));
            p.setItemInHand(InteractionHand.MAIN_HAND, focus.copy());
            HexSuits.tick(p);
            var on = p.getEffect(jump);
            EUGameTests.check(h, on != null && on.getAmplifier() == 2 && on.isAmbient(), "a weaker player potion: the suit's jump boost III is given over it, got " + on);
            var nv = p.getEffect(MobEffects.NIGHT_VISION);
            EUGameTests.check(h, nv != null && nv.getDuration() > 200, "night vision starts above the 200 ticks where it pulses, got " + nv);
            HexSuits.tick(p);
            EUGameTests.check(h, p.getEffect(jump).getAmplifier() == 2 && p.getEffect(jump).isAmbient(), "still the suit's on the next tick");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            HexSuits.tick(p);
            var back = p.getEffect(jump);
            EUGameTests.check(h, back != null && back.getAmplifier() == 0 && !back.isAmbient() && back.getDuration() > 5000, "the suit gone: the player's own weaker potion is back with its time, got " + back);
            EUGameTests.check(h, !p.hasEffect(MobEffects.NIGHT_VISION), "the suit's night vision is gone with it");
            // a stronger player potion is left alone, worn and removed
            p.removeAllEffects();
            p.addEffect(new MobEffectInstance(jump, 1000, 3));
            p.setItemInHand(InteractionHand.MAIN_HAND, focus.copy());
            HexSuits.tick(p);
            var strong = p.getEffect(jump);
            EUGameTests.check(h, strong.getAmplifier() == 3 && !strong.isAmbient() && strong.getDuration() > 900, "a stronger player potion stays as it is under the suit, got " + strong);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            HexSuits.tick(p);
            strong = p.getEffect(jump);
            EUGameTests.check(h, strong != null && strong.getAmplifier() == 3 && strong.getDuration() > 900, "and stays after the suit goes, got " + strong);
            // the other order: the suit first, a weaker potion drunk after it (vanilla then makes the suit's instance non-ambient)
            p.removeAllEffects();
            p.setItemInHand(InteractionHand.MAIN_HAND, focus.copy());
            HexSuits.tick(p);
            p.addEffect(new MobEffectInstance(jump, 6000, 0));
            var drunk = p.getEffect(jump);
            EUGameTests.check(h, drunk.getAmplifier() == 2 && !drunk.isAmbient(), "a weaker potion drunk over the suit's makes vanilla's instance non-ambient (the case being fixed), got " + drunk);
            drunk.tick(p, () -> { });      // a test player's effects do not run down by themselves: one tick, as in the game
            HexSuits.tick(p);
            var topped = p.getEffect(jump);
            EUGameTests.check(h, topped.getAmplifier() == 2 && topped.isAmbient() && topped.getDuration() > 250, "the suit's instance is topped up and ambient again, got " + topped);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            HexSuits.tick(p);
            back = p.getEffect(jump);
            EUGameTests.check(h, back != null && back.getAmplifier() == 0 && !back.isAmbient() && back.getDuration() > 5000, "the focus dropped: the player's potion is back at once, not after 15 s, got " + back);
            // alone, the suit's own is removed the tick the bonus ends
            p.removeAllEffects();
            p.setItemInHand(InteractionHand.MAIN_HAND, focus.copy());
            HexSuits.tick(p);
            EUGameTests.check(h, p.hasEffect(jump) && p.hasEffect(MobEffects.NIGHT_VISION), "alone, the suit gives both effects");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            HexSuits.tick(p);
            EUGameTests.check(h, !p.hasEffect(jump) && !p.hasEffect(MobEffects.NIGHT_VISION), "alone, both go at once when the bonus ends");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void flagOffBody(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p);
            wear(h, p, ASH_, 4);
            HexSuits.tick(p);
            var level = h.getLevel();
            var head = p.getItemBySlot(EquipmentSlot.HEAD);
            head.inventoryTick(level, p, 0, false);
            EUGameTests.check(h, HexSuits.awakenedWorn(head, p) && HexSuits.spiritForm(p), "a worn piece keeps its flag and counts");
            // toggling the flag is not new gear
            var on = head.copy();
            var off = on.copy();
            HexSuits.stripFlag(off);
            var old = off.copy();      // the form older versions wrote when going to sleep
            var hex = new net.minecraft.nbt.CompoundTag();
            hex.putBoolean("awakened", false);
            var root = new net.minecraft.nbt.CompoundTag();
            root.putInt("v", 1);
            root.put("hexsuit", hex);
            old.getOrCreateTag().put(EidolonUnchained.MOD_ID, root);
            EUGameTests.check(h, com.bluelotuscoding.eidolonunchained.world.WorldEvents.onlyWear(on, off) && com.bluelotuscoding.eidolonunchained.world.WorldEvents.onlyWear(old, off) && com.bluelotuscoding.eidolonunchained.world.WorldEvents.onlyWear(on, old),
                    "the spirit flag toggling is not an equip discovery");
            var other = on.copy();
            other.getTag().getCompound(EidolonUnchained.MOD_ID).putInt("x", 1);
            EUGameTests.check(h, !com.bluelotuscoding.eidolonunchained.world.WorldEvents.onlyWear(other, off), "another change under the mod's tag still counts");
            // a piece dropped as an item entity (Q, a death drop) loses it too
            var dropped = head.copy();
            EUGameTests.check(h, HexSuits.isAwakened(dropped), "the copy is flagged");
            dropped.getItem().onEntityItemUpdate(dropped, new net.minecraft.world.entity.item.ItemEntity(level, 0, 0, 0, dropped));
            EUGameTests.check(h, !HexSuits.isAwakened(dropped), "a dropped piece's flag is cleared as it lies there");
            // a piece that leaves the body loses the flag, and until then it is ignored
            var chest = p.getItemBySlot(EquipmentSlot.CHEST);
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            p.getInventory().setItem(20, chest);
            EUGameTests.check(h, HexSuits.isAwakened(chest) && !HexSuits.awakenedWorn(chest, p), "off the body the flag is ignored");
            chest.inventoryTick(level, p, 20, false);
            EUGameTests.check(h, !HexSuits.isAwakened(chest) && (chest.getTag() == null || !chest.getTag().contains(EidolonUnchained.MOD_ID)), "and the piece's next tick clears it, got " + chest.getTag());
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void crestAndSpirit(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p);
            var bladeItem = item(h, "eu_examples:bone_blade");
            var blade = new ItemStack(bladeItem);
            wear(h, p, BONE, 4);
            HexSuits.tick(p);
            EUGameTests.check(h, HexSuits.crestLit(p) && !HexSuits.spiritForm(p), "full set, no blade: the crest glows, no spirit form");
            EUGameTests.check(h, !flagOn(p, EquipmentSlot.CHEST), "no awakened flag on the pieces");
            EUGameTests.check(h, ((HexbladeItem) bladeItem).setAwakened(blade, p, true), "the blade awakens for a follower");
            p.setItemInHand(InteractionHand.MAIN_HAND, blade);
            HexSuits.tick(p);
            EUGameTests.check(h, HexSuits.spiritForm(p), "full set + an awakened Bone Blade in a hand: spirit form");
            for (var slot : EQUIP) EUGameTests.check(h, flagOn(p, slot), slot + " carries the awakened flag");
            var chest = p.getItemBySlot(EquipmentSlot.CHEST).getTag().getCompound(EidolonUnchained.MOD_ID);
            EUGameTests.check(h, chest.getInt("v") == 1 && chest.getCompound("hexsuit").getBoolean("awakened"), "the flag is stored as eidolonunchained:{v:1,hexsuit:{awakened}}");
            EUGameTests.check(h, !HexSuits.bonusActive(p), "spirit form needs no focus, the bonus does");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item(h, BONE + "focus")));
            p.setItemInHand(InteractionHand.OFF_HAND, blade);
            HexSuits.tick(p);
            EUGameTests.check(h, HexSuits.spiritForm(p) && HexSuits.bonusActive(p), "the blade in the off hand counts, with the focus in the main hand");
            EUGameTests.check(h, p.hasEffect(MobEffects.MOVEMENT_SPEED), "the focus's whileWorn ran with spirit = true (speed)");
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.getInventory().setItem(20, blade.copy());        // awake but not held
            HexSuits.tick(p);
            EUGameTests.check(h, !HexSuits.spiritForm(p) && !flagOn(p, EquipmentSlot.CHEST), "the blade only carried in the inventory: no spirit form, flags cleared");
            p.setItemInHand(InteractionHand.OFF_HAND, blade);
            HexSuits.tick(p);
            ((HexbladeItem) bladeItem).setAwakened(blade, p, false);
            HexSuits.tick(p);
            EUGameTests.check(h, !HexSuits.spiritForm(p) && HexSuits.crestLit(p), "the blade asleep: spirit form ends, the crest stays lit");
            ((HexbladeItem) bladeItem).setAwakened(blade, p, true);
            p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            HexSuits.tick(p);
            EUGameTests.check(h, !HexSuits.spiritForm(p) && !HexSuits.crestLit(p) && !flagOn(p, EquipmentSlot.CHEST), "three pieces and an awakened blade: no spirit form, no crest");
            // a piece that was awake when taken off is cleared the tick it is worn again without the set
            wear(h, p, BONE, 4);
            HexSuits.tick(p);
            var chestStack = p.getItemBySlot(EquipmentSlot.CHEST);
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            wear(h, p, BONE, 0);
            p.setItemSlot(EquipmentSlot.CHEST, chestStack);
            HexSuits.tick(p);
            EUGameTests.check(h, !flagOn(p, EquipmentSlot.CHEST), "a lone piece that kept the flag is cleared");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            var api = com.bluelotuscoding.eidolonunchained.api.EUApi.hexSuit(p);
            wear(h, p, BONE, 4);
            HexSuits.tick(p);
            EUGameTests.check(h, SUIT.toString().equals(api.suit()) && api.crestLit() && api.spiritForm() && !api.bonusActive(), "the script helper reports suit, crest, spirit and bonus");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void awakenWhen(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            var suit = HexSuits.find(ASH);
            EUGameTests.check(h, suit != null && suit.focus().settings().awakenWhen != null, "the ash suit has an awakenWhen condition (its major patron is the Apostle)");
            wear(h, p, ASH_, 4);
            HexSuits.tick(p);
            EUGameTests.check(h, HexSuits.crestLit(p) && !HexSuits.spiritForm(p) && !flagOn(p, EquipmentSlot.CHEST), "the condition does not hold: no spirit form");
            follow(h, p);
            HexSuits.tick(p);
            EUGameTests.check(h, HexSuits.spiritForm(p) && flagOn(p, EquipmentSlot.HEAD) && flagOn(p, EquipmentSlot.FEET), "the condition holds with no hexblade at all: spirit form on every piece");
            EUGameTests.check(h, !HexSuits.bonusActive(p), "the override changes the trigger, not the focus rule");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item(h, "eu_tests:ash_focus")));
            HexSuits.tick(p);
            EUGameTests.check(h, HexSuits.bonusActive(p) && p.hasEffect(MobEffects.NIGHT_VISION), "the ash focus's own effect applies with it");
            Patrons.revoke(p, APOSTLE, 0);
            HexSuits.tick(p);
            EUGameTests.check(h, !HexSuits.spiritForm(p) && !flagOn(p, EquipmentSlot.CHEST), "the condition fails again: spirit form ends");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void rejects(GameTestHelper h, String what, Supplier<?> action, String... mustSay) {
        try {
            action.get();
        } catch (IllegalArgumentException | IllegalStateException e) {
            for (var s : mustSay) EUGameTests.check(h, e.getMessage() != null && e.getMessage().contains(s), what + ": the message should say '" + s + "', got: " + e.getMessage());
            return;
        }
        h.fail(what + ": should have been rejected");
    }

    private static void badInput(GameTestHelper h) {
        var probe = EUGameTests.rl("eu_tests:probe");
        rejects(h, "suit id with a space", () -> new HexFocusBuilder(probe).suit("Bad Id"), "hex suit", "not a valid resource location");
        rejects(h, "suit in a reserved namespace", () -> new HexSuitPieceBuilder(probe, ArmorItem.Type.HELMET).suit("minecraft:bone_armor"), "hex suit", "your pack's namespace");
        rejects(h, "empty deity", () -> new HexFocusBuilder(probe).deity(""), "deity", "needs an id");
        rejects(h, "bad effect id", () -> new HexFocusBuilder(probe).effect("No Such:effect!", 0), "effect");
        rejects(h, "instant effect", () -> new HexFocusBuilder(probe).effect("minecraft:instant_health", 0), "instant", "minecraft:instant_health");
        rejects(h, "health boost", () -> new HexFocusBuilder(probe).effect("minecraft:health_boost", 0), "minecraft:health_boost", "attribute");
        rejects(h, "absorption", () -> new HexFocusBuilder(probe).effect("minecraft:absorption", 0), "minecraft:absorption", "attribute");
        var pieceText = String.join("|", HexSuits.attributeProblems("helmet", java.util.List.of(EUGameTests.rl("nope:attr"), EUGameTests.rl("minecraft:generic.armor"))));
        EUGameTests.check(h, pieceText.contains("unknown attribute 'nope:attr'") && pieceText.contains("helmet") && !pieceText.contains("generic.armor"), "a piece's unknown .modifyAttribute id is listed, a known one is not, got " + pieceText);
        rejects(h, "bad geo model id",() -> new HexFocusBuilder(probe).geoModel("Bad Id"), "geoModel", "not a valid resource location");
        rejects(h, "bad attribute id",() -> new HexFocusBuilder(probe).attribute("not valid", 1), "attribute");
        rejects(h, "bad attribute operation", () -> new HexFocusBuilder(probe).attribute("minecraft:generic.max_health", 1, "bogus"), "'addition'", "'multiply_base'", "'multiply_total'");
        rejects(h, "piece without a suit", () -> new HexSuitPieceBuilder(probe, ArmorItem.Type.HELMET).createObject(), ".suit(", "eu_tests:probe");
        rejects(h, "focus without a suit", () -> new HexFocusBuilder(probe).deity("eu_examples:apostle_of_the_soul_deity").createObject(), ".suit(");
        rejects(h, "focus without a deity", () -> new HexFocusBuilder(probe).suit("eu_tests:probe_suit").createObject(), ".deity(", "god");
        // an incomplete or misbound suit: every problem named (what validate() throws at load)
        var empty = new HexSuits.Suit(EUGameTests.rl("eu_tests:empty_suit"));
        var problems = HexSuits.problems(empty);
        var text = String.join("|", problems);
        EUGameTests.check(h, problems.size() == 5 && text.contains("helmet") && text.contains("chestplate") && text.contains("leggings") && text.contains("boots") && text.contains("no focus"),
                "a suit with nothing lists its four missing pieces and the missing focus, got " + problems);
        var settings = new HexFocusItem.Settings();
        settings.suit = EUGameTests.rl("eu_tests:bad_suit");
        settings.deity = EUGameTests.rl("nope:god");
        settings.effects.add(new HexFocusItem.Effect(EUGameTests.rl("nope:effect"), 0));
        settings.attributes.add(new HexFocusItem.Attr(EUGameTests.rl("nope:attribute"), 1, AttributeModifier.Operation.ADDITION));
        settings.effects.add(new HexFocusItem.Effect(EUGameTests.rl("minecraft:absorption"), 0));
        settings.effects.add(new HexFocusItem.Effect(EUGameTests.rl("minecraft:instant_health"), 0));
        text = String.join("|", HexSuits.problems(settings.suit, java.util.EnumSet.allOf(ArmorItem.Type.class), java.util.List.of(settings, settings)));
        EUGameTests.check(h, text.contains("unknown deity 'nope:god'") && text.contains("unknown effect 'nope:effect'") && text.contains("unknown attribute 'nope:attribute'") && text.contains("2 focus items")
                        && text.contains("'minecraft:absorption' that") && text.contains("'minecraft:instant_health' that is instant"),
                "unknown deity, effect, attribute and a second focus are each named, got " + text);
        h.succeed();
    }
}
