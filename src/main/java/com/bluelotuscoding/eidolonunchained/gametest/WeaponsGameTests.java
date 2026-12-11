package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EUConfig;
import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.casting.CasterProfile;
import com.bluelotuscoding.eidolonunchained.casting.CasterProfileResolver;
import com.bluelotuscoding.eidolonunchained.casting.MobCasting;
import com.bluelotuscoding.eidolonunchained.casting.PlayerChantState;
import elucent.eidolon.capability.IReputation;
import elucent.eidolon.util.EntityUtil;
import com.bluelotuscoding.eidolonunchained.api.EUApi;
import com.bluelotuscoding.eidolonunchained.api.HexbladeHelper;
import com.bluelotuscoding.eidolonunchained.api.ScriptedSpell;
import com.bluelotuscoding.eidolonunchained.damage.DivineDamages;
import com.bluelotuscoding.eidolonunchained.kubejs.EUBinding;
import elucent.eidolon.registries.Spells;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeItem;
import com.bluelotuscoding.eidolonunchained.imbue.EUEnchantments;
import com.bluelotuscoding.eidolonunchained.imbue.ImbueCasting;
import com.bluelotuscoding.eidolonunchained.imbue.ImbueNbt;
import com.bluelotuscoding.eidolonunchained.imbue.ImbueRecipe;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import elucent.eidolon.capability.ISoul;
import elucent.eidolon.recipe.WorktableRecipe;
import elucent.eidolon.registries.EidolonAttributes;
import elucent.eidolon.registries.EidolonRecipes;
import elucent.eidolon.registries.Registry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * In-game proofs of imbued weapons, Deity's Protection, divine damage and scripted hexblades (D42-D45, D48, D50-D56),
 * against the example pack (the dev run folders link {@code examples/kubejs}): the Apostle of the Soul Deity, his necrotic
 * damage and devotion curve {@code [[0,1.0],[25,1.15],[100,2.0]]}, his chants and the Bone Blade. Each test uses its own
 * player and mobs (NoAI) and removes the player when done. Damage is measured as health lost on an iron golem with
 * 1000 max health (no armour, no reductions), with Eidolon's magic power multiplier (normally 1) folded in.
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class WeaponsGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation APOSTLE = EUGameTests.rl("eu_examples:apostle_of_the_soul_deity");
    private static final ResourceLocation NECROTIC = EUGameTests.rl("eu_examples:necrotic");
    private static final ResourceLocation UMBRAL = EUGameTests.rl("eu_examples:umbral");
    private static final ResourceLocation CALL_STORM = EUGameTests.rl("eu_examples:call_storm");
    private static final ResourceLocation BONE_SHIELD = EUGameTests.rl("eu_examples:bone_shield");
    private static final ResourceLocation GRAVE_CURSE = EUGameTests.rl("eu_examples:grave_curse");
    private static final ResourceLocation BONE_VOLLEY = EUGameTests.rl("eu_examples:bone_volley");
    private static final ResourceLocation BONE_BLADE = EUGameTests.rl("eu_examples:bone_blade");
    private static final String NECROTIC_RES = "eu_examples:necrotic_resistance";
    private static final String NECROTIC_DMG = "eu_examples:necrotic_damage";
    private static final String UMBRAL_RES = "eu_examples:umbral_resistance";
    private static final String DIVINE_RES = "eidolonunchained:divine_resistance";
    private static final String DIVINE_PEN = "eidolonunchained:divine_penetration";
    private static final List<String> DIVINE_ATTRS = List.of(NECROTIC_RES, NECROTIC_DMG, UMBRAL_RES, "eu_examples:umbral_damage", DIVINE_RES, DIVINE_PEN);
    private static final double EPS = 0.01;

    public WeaponsGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        // imbuing at the worktable (D42, D45)
        t.add(test("", "imbue.generic_recipe", 100, WeaponsGameTests::imbueGeneric));
        t.add(test("", "imbue.scripted_recipes_pin_weapons", 100, WeaponsGameTests::imbueScriptedPins));
        t.add(test("", "imbue.one_chant_per_weapon", 100, WeaponsGameTests::imbueOneChant));
        t.add(test("", "imbue.cycle_next_chant", 100, WeaponsGameTests::imbueCycle));
        t.add(test("", "protect.recipe_binds_deity_chant", 100, WeaponsGameTests::protectGeneric));
        t.add(test("", "protect.chestplate_pinned_to_grave_curse", 100, WeaponsGameTests::protectChestplatePinned));
        t.add(test("_timed", "imbue.right_click_cast_and_stack_cooldown", 200, WeaponsGameTests::imbueCast));
        t.add(test("_timed", "protect.retaliates_on_hit", 200, WeaponsGameTests::protectRetaliates));
        t.add(test("_timed", "protect.shield_casts_on_block", 200, WeaponsGameTests::protectShield));
        // divine damage (D48, D52, D53)
        t.add(test("", "damage.type_tags_and_attributes", 100, WeaponsGameTests::damageTypeAndAttributes));
        t.add(test("", "damage.resistance_penetration_weakness_immunity", 100, WeaponsGameTests::damageMath));
        t.add(test("", "damage.followers_only", 100, WeaponsGameTests::damageFollowersOnly));
        t.add(test("", "damage.devotion_curve", 100, WeaponsGameTests::damageDevotion));
        t.add(test("_timed", "damage.flat_damage_attribute_adds_melee_hit", 200, WeaponsGameTests::damageMeleeBonus));
        // scripted hexblades (D43, D56)
        t.add(test("", "hexblade.awaken_needs_follower_and_charge", 100, WeaponsGameTests::hexbladeAwaken));
        t.add(test("", "hexblade.drain_recharge_hit_energy", 100, WeaponsGameTests::hexbladeEnergy));
        t.add(test("_timed", "hexblade.awakened_hit_is_divine", 200, WeaponsGameTests::hexbladeDivineHit));
        // every remaining option (imbue helper/NBT/recipe forms/config, protection levels, divine damage extras, hexblade options)
        t.add(test("", "imbue.helper_api", 100, WeaponsGameTests::imbueHelper));
        t.add(test("", "imbue.nbt_details", 100, WeaponsGameTests::imbueNbtDetails));
        t.add(test("", "imbue.not_imbuable_chant_and_costs", 100, WeaponsGameTests::imbueNotImbuableAndCosts));
        t.add(test("", "imbue.recipe_schema_forms", 100, WeaponsGameTests::imbueRecipeForms));
        t.add(test("", "imbue.config_max_chants", 100, WeaponsGameTests::imbueConfigMaxChants));
        t.add(test("", "imbue.config_shards_default", 100, WeaponsGameTests::imbueConfigShardsDefault));
        t.add(test("", "imbue.config_cast_cooldown", 100, WeaponsGameTests::imbueConfigCastCooldown));
        t.add(test("", "imbue.hooks_and_right_click_guard", 100, WeaponsGameTests::imbueHooksAndRightClick));
        t.add(test("", "protect.levels_order_and_config", 100, WeaponsGameTests::protectLevelsAndConfig));
        t.add(test("", "damage.name_option", 100, WeaponsGameTests::damageNameOption));
        t.add(test("", "damage.flat_forms_and_weakness_floor_config", 100, WeaponsGameTests::damageMoreMath));
        t.add(test("", "damage.debug_readout", 100, WeaponsGameTests::damageDebugReadout));
        t.add(test("", "damage.curve_points_and_failures", 100, WeaponsGameTests::damageCurve));
        t.add(test("", "damage.binding_damage_source", 100, WeaponsGameTests::damageBindingSource));
        t.add(test("_timed", "damage.queue_hit_api", 200, WeaponsGameTests::damageQueueHit));
        t.add(test("", "hexblade.on_hit_and_while_held_scripts", 100, WeaponsGameTests::hexbladeOnHitAndWhileHeld));
        t.add(test("", "hexblade.patron_revoked_sleeps", 100, WeaponsGameTests::hexbladePatronRevoked));
        t.add(test("", "hexblade.hollow_blade_options", 100, WeaponsGameTests::hexbladeHollowOptions));
        t.add(test("", "hexblade.builder_base_stats", 100, WeaponsGameTests::hexbladeBaseStats));
        t.add(test("", "hexblade.first_grave_blade", 100, WeaponsGameTests::hexbladeFirstGrave));
        t.add(test("", "hexblade.energy_colour_per_god", 20, WeaponsGameTests::hexbladeEnergyColour));
        t.add(test("", "hexblade.awakened_light_block_cleanup", 40, WeaponsGameTests::hexbladeLight));
        t.add(test("", "hexblade.helper_api_and_hexblades_renewed", 100, WeaponsGameTests::hexbladeHelperApi));
        t.add(test("_timed", "hexblade.mob_wielder_hit_is_divine", 200, WeaponsGameTests::hexbladeMobWielder));
        // mobs awaken hexblades (Wave C step 10)
        t.add(test("", "hexblade.mob_devotion_sources", 100, WeaponsGameTests::hexbladeMobDevotion));
        t.add(test("", "hexblade.mob_tick_awaken_drain_sleep", 100, WeaponsGameTests::hexbladeMobTick));
        t.add(test("_timed", "hexblade.mob_real_ticks_awaken_and_divine_hit", 200, WeaponsGameTests::hexbladeMobRealTicks));
        t.add(test("_timed", "hexblade.player_awakened_swing_damages_zombie_then_kills_it", 200, WeaponsGameTests::hexbladePlayerSwingZombie));
        t.add(test("_timed", "hexblade.mob_hit_fires_on_hit_once", 200, WeaponsGameTests::hexbladeMobOnHitOnce));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String batch, String name, int ticks, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_weapons" + batch, EidolonUnchained.MOD_ID + ".weapons." + name, STRUCTURE, ticks, 0, true, fn);
    }

    // ---- imbuing ----

    private static void imbueGeneric(GameTestHelper h) {
        var scroll = scroll(h, CALL_STORM);
        var out = worktable(h, new ItemStack(Items.IRON_SWORD), scroll, 2);
        check(h, out.is(Items.IRON_SWORD) && out.getCount() == 1, "iron sword + call_storm scroll + 2 shards gives one iron sword, got " + out);
        check(h, ImbueNbt.chants(out).equals(List.of(CALL_STORM)), "the sword carries call_storm, got " + ImbueNbt.chants(out));
        var root = out.getTag().getCompound(EidolonUnchained.MOD_ID);
        check(h, root.getInt("v") == 1 && CALL_STORM.toString().equals(root.getCompound("caster_grant").getList("chants", Tag.TAG_STRING).getString(0)),
                "NBT is eidolonunchained:{v:1, caster_grant:{chants:[...]}}, got " + root);
        check(h, CALL_STORM.equals(ImbueNbt.activeChant(out)), "the only chant is the active one");
        check(h, worktable(h, new ItemStack(Items.IRON_SWORD), scroll, 1).isEmpty(), "one shard short (.imbueCost(2)): no result");
        check(h, worktable(h, new ItemStack(Items.STICK), scroll, 2).isEmpty(), "a stick is not imbuable");
        check(h, worktable(h, new ItemStack(Items.IRON_SWORD), new ItemStack(Registry.CHANT_SCROLL.get()), 2).isEmpty(), "a blank scroll imbues nothing");
        h.succeed();
    }

    private static void imbueScriptedPins(GameTestHelper h) {
        var storm = scroll(h, CALL_STORM);
        var volley = scroll(h, BONE_VOLLEY);
        var curse = scroll(h, GRAVE_CURSE);
        var gold = worktable(h, new ItemStack(Items.GOLDEN_SWORD), storm, 2);
        check(h, ImbueNbt.chants(gold).equals(List.of(CALL_STORM)), "golden sword takes call_storm (scripted, 2 shards), got " + gold);
        check(h, worktable(h, new ItemStack(Items.GOLDEN_SWORD), volley, 4).isEmpty(), "golden sword is pinned to call_storm: bone_volley's scroll does nothing");
        var blade = new ItemStack(item(h, BONE_BLADE));
        var cursed = worktable(h, blade, curse, 3);
        check(h, ImbueNbt.chants(cursed).equals(List.of(GRAVE_CURSE)), "bone blade takes grave_curse (scripted, 3 shards), got " + cursed);
        check(h, worktable(h, blade, curse, 2).isEmpty(), "bone blade + grave_curse needs 3 shards");
        check(h, worktable(h, blade, volley, 4).isEmpty(), "bone blade only takes the Apostle's two scripted chants, not bone_volley");
        h.succeed();
    }

    private static void imbueOneChant(GameTestHelper h) {
        if (EUConfig.MAX_IMBUED_CHANTS.get() != 1) {   // the rule under test is the default config
            h.succeed();
            return;
        }
        var sword = worktable(h, new ItemStack(Items.IRON_SWORD), scroll(h, CALL_STORM), 2);
        check(h, ImbueNbt.isImbued(sword), "sword imbued with call_storm");
        check(h, worktable(h, sword, scroll(h, BONE_VOLLEY), 4).isEmpty(), "a weapon carrying a chant refuses another chant's scroll");
        check(h, worktable(h, sword, scroll(h, CALL_STORM), 4).isEmpty(), "the same chant twice: no result");
        check(h, !ImbueNbt.imbue(sword.copy(), BONE_VOLLEY), "ImbueNbt.imbue refuses a second chant too");
        h.succeed();
    }

    private static void imbueCycle(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            var sword = new ItemStack(Items.IRON_SWORD);       // two chants written as the documented NBT (config allows only one by default)
            var list = new ListTag();
            list.add(StringTag.valueOf(CALL_STORM.toString()));
            list.add(StringTag.valueOf(BONE_VOLLEY.toString()));
            var grant = new CompoundTag();
            grant.put("chants", list);
            var root = new CompoundTag();
            root.putInt("v", 1);
            root.put("caster_grant", grant);
            sword.getOrCreateTag().put(EidolonUnchained.MOD_ID, root);
            check(h, ImbueNbt.chants(sword).size() == 2 && ImbueNbt.active(sword) == 0, "two chants, first active");
            ImbueCasting.cycleImbued(p, sword);
            check(h, ImbueNbt.active(sword) == 1 && BONE_VOLLEY.equals(ImbueNbt.activeChant(sword)), "next chant: bone_volley active, got " + ImbueNbt.activeChant(sword));
            check(h, sword.getTag().getCompound(EidolonUnchained.MOD_ID).getCompound("imbue").getInt("active") == 1, "active index saved as imbue.active");
            ImbueCasting.cycleImbued(p, sword);
            check(h, ImbueNbt.active(sword) == 0, "cycling wraps back to the first chant");
            var single = new ItemStack(Items.IRON_SWORD);
            ImbueNbt.imbue(single, CALL_STORM);
            ImbueCasting.cycleImbued(p, single);
            check(h, ImbueNbt.active(single) == 0, "one chant: nothing to cycle");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void protectGeneric(GameTestHelper h) {
        var curse = scroll(h, GRAVE_CURSE);
        var boots = protectionPiece(Items.DIAMOND_BOOTS, 1);
        var out = worktable(h, boots, curse, 4);
        check(h, GRAVE_CURSE.equals(ImbueNbt.protectionChant(out)), "boots with Deity's Protection take grave_curse, got " + out);
        check(h, APOSTLE.equals(ImbueNbt.protectionDeity(out)), "the bound deity is the chant's, got " + ImbueNbt.protectionDeity(out));
        check(h, ImbueNbt.protectionLevel(out) == 1, "the enchantment level is kept");
        check(h, worktable(h, new ItemStack(Items.DIAMOND_BOOTS), curse, 4).isEmpty(), "boots without Deity's Protection: no result");
        check(h, worktable(h, boots, scroll(h, CALL_STORM), 4).isEmpty(), "call_storm is not deity-bound: no result");
        check(h, worktable(h, out, curse, 4).isEmpty(), "grave_curse already bound: no result");
        h.succeed();
    }

    /** apostle_of_the_soul_deity/recipes.js: protect('eu_examples:grave_curse', '#forge:armors/chestplates', 1) pins chest armour to grave_curse. */
    private static void protectChestplatePinned(GameTestHelper h) {
        var chest = protectionPiece(Items.DIAMOND_CHESTPLATE, 1);
        var curse = worktable(h, chest, scroll(h, GRAVE_CURSE), 1);
        check(h, GRAVE_CURSE.equals(ImbueNbt.protectionChant(curse)), "chestplate + grave_curse + 1 shard binds it, got " + curse);
        check(h, worktable(h, chest, scroll(h, BONE_SHIELD), 4).isEmpty(),
                "chest armour is pinned to grave_curse: bone_shield's scroll must do nothing");
        h.succeed();
    }

    private static void imbueCast(GameTestHelper h) {
        var p = EUGameTests.player(h);
        boolean handedOff = false;
        try {
            p.setGameMode(GameType.CREATIVE);                  // no mana needed; flying so the ticking player stays put
            p.getAbilities().flying = true;
            follow(h, p, 10);
            check(h, EUGameTests.reputation(p, APOSTLE) >= 10, "bone_shield needs reputation 10, got " + EUGameTests.reputation(p, APOSTLE));
            var sword = new ItemStack(Items.IRON_SWORD);
            check(h, ImbueNbt.imbue(sword, BONE_SHIELD), "bone_shield imbued");
            p.setItemInHand(InteractionHand.MAIN_HAND, sword);
            var twin = sword.copy();
            var held = ImbueCasting.heldImbued(p);
            check(h, held == p.getMainHandItem(), "the main-hand imbued weapon is the one cast from");
            long now = h.getLevel().getGameTime();
            check(h, ImbueCasting.castImbued(p, held), "right-click cast starts");
            check(h, PlayerChantState.of(p).isBusy(), "the chant builds up (signs, then the wind-up)");
            int cd = EUConfig.IMBUE_CAST_COOLDOWN_TICKS.get();
            if (cd > 0) {
                check(h, ImbueNbt.isOnCooldown(held, now) && Math.abs(ImbueNbt.cooldownRemaining(held, now) - cd) < 0.5, "the stack is on its " + cd + "-tick chant cooldown");
                check(h, held.getTag().getCompound(EidolonUnchained.MOD_ID).getCompound("cooldown").getLong("until") == now + cd, "cooldown saved on the stack as cooldown.until");
            }
            check(h, !ImbueNbt.isOnCooldown(twin, now), "an identical sword is not on cooldown (per stack)");
            check(h, !p.getCooldowns().isOnCooldown(Items.IRON_SWORD), "vanilla's per-item cooldown is untouched");
            check(h, !ImbueCasting.castImbued(p, held), "a second right-click while chanting does nothing");
            h.onEachTick(() -> {                                // the test player has no ticking connection: tick it as the server would
                if (!p.isRemoved()) p.doTick();
            });
            h.runAfterDelay(60, () -> {
                try {
                    var res = p.getEffect(MobEffects.DAMAGE_RESISTANCE);
                    check(h, res != null && res.getAmplifier() == 1, "bone_shield was cast after the build-up: Resistance II, got " + res);
                    check(h, !PlayerChantState.of(p).isBusy(), "the chant finished");
                    h.succeed();
                } finally {
                    EUGameTests.leave(p);
                }
            });
            handedOff = true;
        } finally {
            if (!handedOff) EUGameTests.leave(p);
        }
    }

    private static void protectRetaliates(GameTestHelper h) {
        var p = EUGameTests.player(h);
        boolean handedOff = false;
        try {
            p.setGameMode(GameType.SURVIVAL);
            var skel = mob(h, EntityType.WITHER_SKELETON, 4, 6);   // fire-proof: no sun damage noise
            check(h, Patrons.isFollower(skel, APOSTLE), "wither skeletons follow the Apostle (#minecraft:skeletons)");
            skel.setItemSlot(EquipmentSlot.CHEST, bound(Items.DIAMOND_CHESTPLATE, 1));
            var piece = skel.getItemBySlot(EquipmentSlot.CHEST);
            var soul = fillMana(h, skel);
            int cost = (int) Math.ceil(spellCost(h, GRAVE_CURSE) * share(1));
            long now = h.getLevel().getGameTime();
            skel.hurt(p.damageSources().playerAttack(p), 1f);
            int cd = cooldown(1);
            check(h, ImbueNbt.isOnCooldown(piece, now) && Math.abs(ImbueNbt.cooldownRemaining(piece, now) - cd) < 0.5, "the piece retaliated: " + cd + "-tick cooldown on the stack");
            check(h, Math.abs(soul.getMagic() - (100 - cost)) < EPS, "the wearer paid " + cost + " mana, has " + soul.getMagic());
            skel.invulnerableTime = 0;
            skel.hurt(p.damageSources().playerAttack(p), 1f);
            check(h, Math.abs(soul.getMagic() - (100 - cost)) < EPS, "on cooldown: no second retaliation, mana " + soul.getMagic());
            var zombie = mob(h, EntityType.ZOMBIE, 1, 6);
            zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            zombie.setItemSlot(EquipmentSlot.CHEST, bound(Items.DIAMOND_CHESTPLATE, 1));
            zombie.hurt(p.damageSources().playerAttack(p), 1f);
            check(h, !ImbueNbt.isOnCooldown(zombie.getItemBySlot(EquipmentSlot.CHEST), now), "a zombie does not follow the Apostle: its piece stays silent");
            zombie.discard();
            float hp = p.getHealth();
            double mp = magicPower(skel);
            h.runAfterDelay(40, () -> {                        // the mob builds the chant: 3 signs, then grave_curse's 5-tick wind-up
                try {
                    check(h, p.hasEffect(MobEffects.WITHER), "grave_curse hit the attacker (wither)");
                    check(h, Math.abs((hp - p.getHealth()) - 4 * mp) < EPS, "grave_curse dealt 4 necrotic, attacker lost " + (hp - p.getHealth()));
                    check(h, p.getLastDamageSource() != null && p.getLastDamageSource().is(key(NECROTIC)), "the retaliation was necrotic damage");
                    h.succeed();
                } finally {
                    EUGameTests.leave(p);
                }
            });
            handedOff = true;
        } finally {
            if (!handedOff) EUGameTests.leave(p);
        }
    }

    private static void protectShield(GameTestHelper h) {
        var p = EUGameTests.player(h);              // stands at (4,1,4); the skeleton at (4,1,6) faces north, towards it
        boolean handedOff = false;
        try {
            p.setGameMode(GameType.SURVIVAL);
            var skel = mob(h, EntityType.WITHER_SKELETON, 4, 6);
            skel.setYRot(180);
            skel.setYBodyRot(180);
            skel.setYHeadRot(180);
            skel.setItemSlot(EquipmentSlot.OFFHAND, bound(Items.SHIELD, 1));
            skel.startUsingItem(InteractionHand.OFF_HAND);
            var soul = fillMana(h, skel);
            int cost = (int) Math.ceil(spellCost(h, GRAVE_CURSE) * share(1));
            h.runAfterDelay(8, () -> {                          // a shield blocks after 5 ticks of use
                try {
                    check(h, skel.isBlocking(), "the skeleton raises its shield");
                    var shield = skel.getOffhandItem();
                    float hp = skel.getHealth();
                    long now = h.getLevel().getGameTime();
                    skel.hurt(p.damageSources().playerAttack(p), 2f);
                    check(h, skel.getHealth() == hp, "the hit was blocked");
                    check(h, ImbueNbt.isOnCooldown(shield, now), "the shield cast its chant on block (cooldown on the stack)");
                    check(h, Math.abs(soul.getMagic() - (100 - cost)) < EPS, "the wearer paid " + cost + " mana, has " + soul.getMagic());
                    skel.invulnerableTime = 0;
                    skel.hurt(p.damageSources().playerAttack(p), 2f);
                    check(h, skel.isBlocking() && skel.getHealth() == hp, "a shield on chant cooldown still blocks");
                    check(h, Math.abs(soul.getMagic() - (100 - cost)) < EPS, "on cooldown: no second cast");
                    h.succeed();
                } finally {
                    EUGameTests.leave(p);
                }
            });
            handedOff = true;
        } finally {
            if (!handedOff) EUGameTests.leave(p);
        }
    }

    // ---- divine damage ----

    private static void damageTypeAndAttributes(GameTestHelper h) {
        var level = h.getLevel();
        var d = DivineDamages.get(NECROTIC);
        check(h, d != null && APOSTLE.equals(d.owner), "necrotic is declared and belongs to the Apostle");
        check(h, "Necrotic".equals(d.displayName()), "display name from the id: " + d.displayName());
        check(h, level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).containsKey(d.key()), "the necrotic damage type was generated");
        var umbral = DivineDamages.get(UMBRAL);
        check(h, umbral != null && EUGameTests.rl("eidolon:dark").equals(umbral.owner), "umbral belongs to the Dark");
        var src = DivineDamages.source(NECROTIC, level, null);
        check(h, src.is(d.key()), "the source has the necrotic type");
        check(h, src.is(DamageTypeTags.BYPASSES_ARMOR), "#minecraft:bypasses_armor");
        check(h, src.is(TagKey.create(Registries.DAMAGE_TYPE, EUGameTests.rl("forge:is_magic"))), "#forge:is_magic");
        check(h, src.is(TagKey.create(Registries.DAMAGE_TYPE, EUGameTests.rl("eidolonunchained:is_divine"))), "#eidolonunchained:is_divine");
        var p = EUGameTests.player(h);
        try {
            check(h, DivineDamages.source(NECROTIC, level, p).getEntity() == p, "the source carries the attacker");
            var pig = EntityType.PIG.create(level);
            for (var id : DIVINE_ATTRS) {
                var attr = attr(h, id);
                check(h, pig.getAttribute(attr) != null && p.getAttribute(attr) != null, id + " is on every living entity");
            }
            check(h, d.damageAttribute() == attr(h, NECROTIC_DMG), "damageAttribute() is the registered necrotic_damage");
            try {
                DivineDamages.source(EUGameTests.rl("eu_examples:no_such_damage"), level, null);
                h.fail("an unknown damage type must throw");
            } catch (IllegalArgumentException expected) {
                // the documented error
            }
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    /** D48/D49 with 20 damage from a follower at reputation 0 (devotion x1.0): (amount - flat) x (1 - percent). */
    private static void damageMath(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            follow(h, p, 0);
            check(h, apostleDevotion(EUGameTests.reputation(p, APOSTLE)) == 1.0, "reputation 0: devotion x1.0");
            var g = golem(h, 4, 6);
            var src = DivineDamages.source(NECROTIC, h.getLevel(), p);
            double mp = magicPower(p), floor = EUConfig.DIVINE_WEAKNESS_FLOOR.get();
            var add = AttributeModifier.Operation.ADDITION;
            var base = AttributeModifier.Operation.MULTIPLY_BASE;
            var total = AttributeModifier.Operation.MULTIPLY_TOTAL;

            clear(h, g, p);
            expect(h, g, src, 20, 20 * mp, "no resistance");
            mod(h, g, NECROTIC_RES, 4, add); mod(h, g, NECROTIC_RES, 0.25, base);
            expect(h, g, src, 20, 12 * mp, "4 flat + 25%: (20 - 4) x 0.75");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, 2, add); mod(h, g, DIVINE_RES, 2, add); mod(h, g, DIVINE_RES, 0.25, total);
            expect(h, g, src, 20, 12 * mp, "per-damage and global resistance add up (MULTIPLY_TOTAL counts as percent)");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, 1.5, base); mod(h, p, DIVINE_PEN, 0.6, base);
            expect(h, g, src, 20, 2 * mp, "150% resistance - 60% penetration = 90%: 10% gets through");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, 1.0, base);
            expect(h, g, src, 20, 0, "100% resistance: immune");
            mod(h, g, NECROTIC_RES, -10, add);
            expect(h, g, src, 20, 0, "100% resistance blocks even with a flat weakness");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, -0.5, base);
            expect(h, g, src, 20, 20 * (1 - Math.max(-0.5, floor)) * mp, "50% weakness amplifies (down to the floor " + floor + ")");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, -3, base);
            expect(h, g, src, 20, 20 * (1 - Math.max(-3, floor)) * mp, "300% weakness stops at the floor " + floor);
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, 2, add); mod(h, p, DIVINE_PEN, 5, add);
            expect(h, g, src, 20, 23 * mp, "5 flat penetration through 2 flat resistance: 3 extra damage");
            clear(h, g, p);
            mod(h, p, NECROTIC_DMG, 0.5, base); mod(h, g, NECROTIC_RES, 4, add);
            expect(h, g, src, 20, 26 * mp, "+50% necrotic damage, then 4 flat: 20 x 1.5 - 4");
            clear(h, g, p);
            mod(h, g, UMBRAL_RES, 1.0, base);
            expect(h, g, src, 20, 20 * mp, "umbral resistance does not stop necrotic");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, 4, add);
            expect(h, g, DivineDamages.source(NECROTIC, h.getLevel(), null), 20, 16, "no attacker: resistance still applies");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void damageFollowersOnly(GameTestHelper h) {
        var q = EUGameTests.player(h);              // never pledged
        try {
            var level = h.getLevel();
            var g = golem(h, 4, 6);
            clear(h, g, q);
            mod(h, g, NECROTIC_RES, 4, AttributeModifier.Operation.ADDITION);
            mod(h, g, NECROTIC_RES, 0.5, AttributeModifier.Operation.MULTIPLY_BASE);
            check(h, !Patrons.isFollower(q, APOSTLE), "the player does not follow the Apostle");
            expect(h, g, DivineDamages.source(NECROTIC, level, q), 20, 20 * magicPower(q), "a non-follower deals plain magic: no resistance");
            var skel = EntityType.WITHER_SKELETON.create(level);
            check(h, Patrons.isFollower(skel, APOSTLE), "wither skeletons follow the Apostle");
            expect(h, g, DivineDamages.source(NECROTIC, level, skel), 20, (20 - 4) * 0.5 * magicPower(skel), "a follower mob deals it as divine (no devotion for mobs)");
            var zombie = EntityType.ZOMBIE.create(level);
            check(h, !Patrons.isFollower(zombie, APOSTLE), "zombies do not follow the Apostle");
            expect(h, g, DivineDamages.source(NECROTIC, level, zombie), 20, 20 * magicPower(zombie), "a non-follower mob deals plain magic");
            h.succeed();
        } finally {
            EUGameTests.leave(q);
        }
    }

    private static void damageDevotion(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            follow(h, p, 0);
            var g = golem(h, 4, 6);
            clear(h, g, p);
            var src = DivineDamages.source(NECROTIC, h.getLevel(), p);
            double mp = magicPower(p);
            expect(h, g, src, 20, 20 * mp, "reputation 0: x1.0");
            Patrons.setReputation(p, APOSTLE, 10);
            double rep = EUGameTests.reputation(p, APOSTLE);
            check(h, rep > 0, "reputation rose, got " + rep);
            double dev = apostleDevotion(rep);
            check(h, dev > 1.0, "the curve rises with reputation");
            expect(h, g, src, 20, 20 * dev * mp, "reputation " + rep + ": x" + dev + " (linear between [0,1.0] and [25,1.15])");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void damageMeleeBonus(GameTestHelper h) {
        var p = EUGameTests.player(h);
        var q = EUGameTests.player(h);
        boolean handedOff = false;
        try {
            follow(h, p, 0);
            var g = golem(h, 2, 6);
            var g2 = golem(h, 6, 6);
            clear(h, g, p);
            clear(h, g2, q);
            mod(h, p, NECROTIC_DMG, 3, AttributeModifier.Operation.ADDITION);
            mod(h, q, NECROTIC_DMG, 3, AttributeModifier.Operation.ADDITION);
            float full = g.getHealth();
            g.hurt(p.damageSources().playerAttack(p), 2f);
            g2.hurt(q.damageSources().playerAttack(q), 2f);
            check(h, Math.abs(full - g.getHealth() - 2) < EPS && Math.abs(full - g2.getHealth() - 2) < EPS, "the melee hits are physical 2");
            double extra = 3 * apostleDevotion(EUGameTests.reputation(p, APOSTLE)) * magicPower(p);
            h.runAfterDelay(3, () -> {                         // the divine hit is queued to the end of the tick
                try {
                    check(h, Math.abs(full - g.getHealth() - (2 + extra)) < EPS, "+3 flat necrotic damage added its own divine hit, lost " + (full - g.getHealth()));
                    check(h, g.getLastDamageSource() != null && g.getLastDamageSource().is(key(NECROTIC)), "the extra hit was necrotic");
                    check(h, Math.abs(full - g2.getHealth() - 2) < EPS, "a non-follower's flat necrotic damage does nothing, lost " + (full - g2.getHealth()));
                    h.succeed();
                } finally {
                    EUGameTests.leave(p);
                    EUGameTests.leave(q);
                }
            });
            handedOff = true;
        } finally {
            if (!handedOff) {
                EUGameTests.leave(p);
                EUGameTests.leave(q);
            }
        }
    }

    // ---- hexblades ----

    private static void hexbladeAwaken(GameTestHelper h) {
        var hb = blade(h);
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            var stack = new ItemStack(hb);
            check(h, APOSTLE.equals(hb.deity()) && NECROTIC.equals(hb.settings().divineDamage), "the Bone Blade is the Apostle's, divine damage necrotic");
            check(h, !hb.setAwakened(stack, p, true) && !HexbladeItem.isAwakened(stack), "not a follower: the blade stays dormant");
            follow(h, p, 10);
            double rep = EUGameTests.reputation(p, APOSTLE);
            stack.setDamageValue(10);
            check(h, !hb.setAwakened(stack, p, true), "not fully charged: cannot awaken");
            stack.setDamageValue(0);
            double dormant = attack(hb, stack);
            EUGameTests.told(p);
            check(h, hb.setAwakened(stack, p, true) && HexbladeItem.isAwakened(stack), "a charged blade awakens for a follower");
            check(h, Math.abs(HexbladeItem.awakenedDamage(stack) - (2 + rep / 10)) < EPS, "awakened damage = 2 + devotion/10, got " + HexbladeItem.awakenedDamage(stack));
            check(h, Math.abs(HexbladeItem.awakenedSpeed(stack) - 0.2) < EPS, "awakened speed 0.2");
            check(h, Math.abs(HexbladeItem.elementalPower(stack) - rep / 10) < EPS, "elemental = devotion / 10, got " + HexbladeItem.elementalPower(stack));
            check(h, Math.abs(hb.awakenedBonus(stack) - (HexbladeItem.awakenedDamage(stack) + HexbladeItem.elementalPower(stack))) < EPS, "a divine blade's elemental power joins its attack");
            check(h, Math.abs(attack(hb, stack) - dormant - hb.awakenedBonus(stack)) < EPS, "the attack damage modifier grows by the awakened bonus");
            check(h, NECROTIC.equals(hb.awakenedDivineDamage(stack)), "awakened hits are necrotic");
            check(h, stack.getTag().getCompound(EidolonUnchained.MOD_ID).getCompound("hexblade").getBoolean("awakened"), "state saved in eidolonunchained.hexblade");
            var lines = EUGameTests.told(p);
            check(h, lines.stream().anyMatch(hb.settings().dialogue::contains), "the blade spoke one of its lines, got " + lines);
            hb.toggle(stack, p);
            check(h, !HexbladeItem.isAwakened(stack) && HexbladeItem.awakenedDamage(stack) == 0 && hb.awakenedDivineDamage(stack) == null, "toggle puts it back to sleep");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void hexbladeEnergy(GameTestHelper h) {
        var hb = blade(h);
        var s = hb.settings();
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            var level = h.getLevel();
            var stack = new ItemStack(hb);
            check(h, hb.setAwakened(stack, p, true), "awakened");
            stack.inventoryTick(level, p, 0, true);
            check(h, stack.getDamageValue() == s.drainPerTick, "awakened, a tick drains " + s.drainPerTick + ", damage " + stack.getDamageValue());
            int spent = hb.getMaxDamage(stack) - (s.rechargePerTick + 1);
            stack.setDamageValue(spent);
            stack.inventoryTick(level, p, 0, true);
            check(h, !HexbladeItem.isAwakened(stack) && stack.getDamageValue() == spent, "spent (reserve " + (s.rechargePerTick + 1) + "): the blade sleeps");
            stack.setDamageValue(100);
            stack.inventoryTick(level, p, 0, true);
            check(h, stack.getDamageValue() == 100 - s.rechargePerTick, "dormant, a tick recharges " + s.rechargePerTick + ", damage " + stack.getDamageValue());
            var g = golem(h, 4, 6);
            stack.setDamageValue(50);
            g.invulnerableTime = 15;
            hb.hurtEnemy(stack, g, p);
            check(h, stack.getDamageValue() == Math.max(0, 50 - s.hitEnergy), "a hit restores " + s.hitEnergy + ", damage " + stack.getDamageValue());
            if (s.noInvulnerabilityFrames) check(h, g.invulnerableTime == 0, "no invulnerability frames after a hexblade hit");
            p.setGameMode(GameType.CREATIVE);
            stack.setDamageValue(0);
            check(h, hb.setAwakened(stack, p, true), "awakened again");
            stack.inventoryTick(level, p, 0, true);
            check(h, stack.getDamageValue() == 0 && HexbladeItem.isAwakened(stack), "creative: no drain");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void hexbladeDivineHit(GameTestHelper h) {
        var hb = blade(h);
        var p = EUGameTests.player(h);
        boolean handedOff = false;
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            var stack = new ItemStack(hb);
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var held = p.getMainHandItem();
            check(h, hb.setAwakened(held, p, true), "awakened");
            var g = golem(h, 4, 6);
            clear(h, g, p);
            float full = g.getHealth();
            double dev = apostleDevotion(EUGameTests.reputation(p, APOSTLE));
            g.hurt(p.damageSources().playerAttack(p), 6f);
            check(h, g.getHealth() == full, "the physical part of an awakened hit is replaced");
            h.runAfterDelay(3, () -> {
                try {
                    check(h, Math.abs(full - g.getHealth() - 6 * dev * magicPower(p)) < EPS, "the whole hit came back as necrotic x devotion " + dev + ", lost " + (full - g.getHealth()));
                    check(h, g.getLastDamageSource() != null && g.getLastDamageSource().is(key(NECROTIC)), "the hit was necrotic");
                    hb.setAwakened(held, p, false);
                    g.setHealth(g.getMaxHealth());
                    g.invulnerableTime = 0;
                    g.hurt(p.damageSources().playerAttack(p), 6f);
                    check(h, Math.abs(g.getMaxHealth() - g.getHealth() - 6) < EPS && g.getLastDamageSource().is(DamageTypes.PLAYER_ATTACK), "a dormant blade's hit stays physical");
                    h.succeed();
                } finally {
                    EUGameTests.leave(p);
                }
            });
            handedOff = true;
        } finally {
            if (!handedOff) EUGameTests.leave(p);
        }
    }

    // ================= remaining options: imbue / protect =================

    private static final ResourceLocation HOLLOW_WHISPER = EUGameTests.rl("eu_examples:hollow_whisper");   // .notImbuable() (common/chants.js)
    private static final ResourceLocation SHADOW_BOLT = EUGameTests.rl("eu_examples:shadow_bolt");
    private static final ResourceLocation DARK_REBUKE = EUGameTests.rl("eu_examples:dark_rebuke");
    private static final ResourceLocation HOLLOW_BLADE = EUGameTests.rl("eu_examples:hollow_blade");
    private static final ResourceLocation RADIANT = EUGameTests.rl("eu_examples:radiant");
    private static final ResourceLocation THE_DARK = EUGameTests.rl("eidolon:dark");

    /** EidolonUnchained.imbued(stack) and .scroll(id): every method, its false/throw cases. */
    private static void imbueHelper(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            check(h, EUApi.imbued(new ItemStack(Items.IRON_SWORD)).isImbuable(), "a tiered weapon is imbuable");
            check(h, EUApi.imbued(new ItemStack(Items.TRIDENT)).isImbuable(), "a trident is imbuable");
            check(h, !EUApi.imbued(new ItemStack(Items.STICK)).isImbuable() && !EUApi.imbued(new ItemStack(Items.BOW)).isImbuable(), "a stick and a bow are not imbuable");
            check(h, !EUApi.imbued(ItemStack.EMPTY).isImbuable() && !EUApi.imbued(null).isImbuable(), "empty / null stacks: not imbuable, no exception");
            var sword = new ItemStack(Items.IRON_SWORD);
            var im = EUApi.imbued(sword);
            check(h, im.chants().isEmpty() && im.active() == null, "a plain sword has no chants and no active chant");
            check(h, !im.cast(p), "nothing imbued: cast() does nothing");
            check(h, im.imbue(CALL_STORM.toString()), "imbue(call_storm) adds the chant");
            check(h, im.chants().equals(List.of(CALL_STORM.toString())) && CALL_STORM.toString().equals(im.active()), "chants() and active() read it back, got " + im.chants() + " / " + im.active());
            check(h, !im.imbue(CALL_STORM.toString()), "the same chant twice: false");
            if (EUConfig.MAX_IMBUED_CHANTS.get() == 1) check(h, !im.imbue(BONE_VOLLEY.toString()), "one chant per weapon: a second chant is refused");
            check(h, im.setActive(5) == im, "setActive returns the helper");
            check(h, CALL_STORM.toString().equals(im.active()), "setActive wraps around the chant count, active " + im.active());
            try {
                im.imbue("eu_examples:no_such_chant");
                h.fail("imbue of an unknown chant must throw");
            } catch (IllegalArgumentException expected) {
                // the documented error
            }
            check(h, !EUApi.imbued(new ItemStack(Items.IRON_SWORD)).imbue(HOLLOW_WHISPER.toString()), "a .notImbuable() chant: imbue() is false");
            check(h, im.remove(CALL_STORM.toString()) && im.chants().isEmpty() && !im.remove(CALL_STORM.toString()), "remove() once true, then false");
            check(h, !sword.getTag().getCompound(EidolonUnchained.MOD_ID).contains("caster_grant"), "an emptied weapon drops its caster_grant NBT");

            var boots = new ItemStack(Items.DIAMOND_BOOTS);
            var pr = EUApi.imbued(boots);
            check(h, pr.protectionLevel() == 0 && pr.protectionChant() == null, "plain boots: no protection");
            check(h, !pr.protect(GRAVE_CURSE.toString()), "without Deity's Protection, protect() is false");
            boots.enchant(EUEnchantments.DEITYS_PROTECTION.get(), 2);
            check(h, pr.protectionLevel() == 2 && pr.protectionChant() == null, "enchanted: level 2, nothing bound yet");
            check(h, !pr.protect(CALL_STORM.toString()), "call_storm is not deity-bound: false");
            check(h, pr.protect(GRAVE_CURSE.toString()) && GRAVE_CURSE.toString().equals(pr.protectionChant()), "protect(grave_curse) binds it, got " + pr.protectionChant());
            check(h, APOSTLE.equals(ImbueNbt.protectionDeity(boots)), "the bound deity is the chant's");
            check(h, pr.unprotect() == pr && pr.protectionChant() == null && ImbueNbt.protectionDeity(boots) == null && pr.protectionLevel() == 2, "unprotect() clears chant and deity, keeps the enchantment");
            try {
                pr.protect("eu_examples:no_such_chant");
                h.fail("protect of an unknown chant must throw");
            } catch (IllegalArgumentException expected) {
                // the documented error
            }
            try {
                pr.protect(Spells.FROST_CHANT.getRegistryName().toString());
                h.fail("protect of a non-scripted chant must throw");
            } catch (IllegalArgumentException expected) {
                // the documented error
            }

            var scroll = EUApi.scroll(CALL_STORM.toString());
            check(h, !scroll.isEmpty() && ItemStack.matches(scroll, ImbueRecipe.scrollFor(CALL_STORM)), "EidolonUnchained.scroll(id) is the chant's written scroll");
            check(h, EUApi.scroll("eu_examples:no_such_chant").isEmpty(), "a chant without a recipe: empty scroll");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void imbueNbtDetails(GameTestHelper h) {
        var legacy = new ItemStack(Items.IRON_SWORD);               // items imbued before D40 wrote "spells"
        var list = new ListTag();
        list.add(StringTag.valueOf(CALL_STORM.toString()));
        list.add(StringTag.valueOf("Not A Valid:id!"));
        var grant = new CompoundTag();
        grant.put("spells", list);
        var root = new CompoundTag();
        root.putInt("v", 1);
        root.put("caster_grant", grant);
        legacy.getOrCreateTag().put(EidolonUnchained.MOD_ID, root);
        check(h, ImbueNbt.chants(legacy).equals(List.of(CALL_STORM)), "the legacy 'spells' list is read, an invalid id skipped, got " + ImbueNbt.chants(legacy));
        check(h, ImbueNbt.removeChant(legacy, CALL_STORM) || ImbueNbt.chants(legacy).isEmpty(), "a legacy chant can be removed");

        var two = new ItemStack(Items.IRON_SWORD);
        var l2 = new ListTag();
        l2.add(StringTag.valueOf(CALL_STORM.toString()));
        l2.add(StringTag.valueOf(BONE_VOLLEY.toString()));
        var g2 = new CompoundTag();
        g2.put("chants", l2);
        var r2 = new CompoundTag();
        r2.putInt("v", 1);
        r2.put("caster_grant", g2);
        two.getOrCreateTag().put(EidolonUnchained.MOD_ID, r2);
        ImbueNbt.setActive(two, 3);
        check(h, ImbueNbt.active(two) == 1, "active index 3 of 2 chants wraps to 1, got " + ImbueNbt.active(two));
        ImbueNbt.setActive(two, -7);
        check(h, ImbueNbt.active(two) == 0 && CALL_STORM.equals(ImbueNbt.activeChant(two)), "a negative index is stored as 0");
        check(h, ImbueNbt.removeChant(two, CALL_STORM) && ImbueNbt.chants(two).equals(List.of(BONE_VOLLEY)) && ImbueNbt.active(two) == 0, "removing the first leaves the second active");
        check(h, ImbueNbt.removeChant(two, BONE_VOLLEY) && !ImbueNbt.isImbued(two), "removing the last un-imbues");
        var cleaned = two.getTag().getCompound(EidolonUnchained.MOD_ID);
        check(h, !cleaned.contains("caster_grant") && !cleaned.contains("imbue"), "an emptied weapon keeps neither caster_grant nor imbue: " + cleaned);
        var plain = new ItemStack(Items.IRON_SWORD);
        check(h, ImbueNbt.active(plain) == -1 && ImbueNbt.activeChant(plain) == null && !ImbueNbt.removeChant(plain, CALL_STORM), "a plain sword: active -1, no active chant, nothing to remove");

        var cd = new ItemStack(Items.IRON_SWORD);
        ImbueNbt.setCooldown(cd, 100, 40);
        check(h, Math.abs(ImbueNbt.cooldownRemaining(cd, 100) - 40) < EPS && Math.abs(ImbueNbt.cooldownRemaining(cd, 120) - 20) < EPS, "cooldown counts down from 40");
        check(h, Math.abs(ImbueNbt.cooldownFraction(cd, 120) - 0.5f) < EPS && Math.abs(ImbueNbt.cooldownFraction(cd, 100) - 1f) < EPS, "fraction 1 at the start, 0.5 halfway");
        check(h, ImbueNbt.isOnCooldown(cd, 139) && !ImbueNbt.isOnCooldown(cd, 140) && ImbueNbt.cooldownFraction(cd, 140) == 0, "over exactly when 'until' is reached");
        check(h, Math.abs(ImbueNbt.cooldownRemaining(cd, 60) - 40) < EPS, "a stack from a world with an earlier game time is capped at the total, got " + ImbueNbt.cooldownRemaining(cd, 60));
        ImbueNbt.setCooldown(cd, 100, 0);
        check(h, !ImbueNbt.isOnCooldown(cd, 100) && !cd.getTag().getCompound(EidolonUnchained.MOD_ID).contains("cooldown"), "0 ticks removes the cooldown");
        ImbueNbt.setCooldown(ItemStack.EMPTY, 100, 40);
        check(h, ImbueNbt.cooldownFraction(new ItemStack(Items.IRON_SWORD), 5) == 0, "no cooldown: fraction 0");

        check(h, ImbueNbt.isImbuable(new ItemStack(Items.GOLDEN_AXE)) && ImbueNbt.isImbuable(new ItemStack(Items.NETHERITE_SWORD)), "tools and swords (TieredItem) are imbuable");
        check(h, !ImbueNbt.isImbuable(new ItemStack(Items.SHIELD)) && !ImbueNbt.isImbuable(ItemStack.EMPTY), "a shield and nothing are not");
        h.succeed();
    }

    private static void imbueNotImbuableAndCosts(GameTestHelper h) {
        check(h, Spells.find(HOLLOW_WHISPER) instanceof ScriptedSpell, "hollow_whisper (examples common/chants.js) is a scripted chant");
        var whisper = (ScriptedSpell) Spells.find(HOLLOW_WHISPER);
        check(h, !whisper.isImbuable(), ".notImbuable() sets isImbuable false");
        var storm = (ScriptedSpell) Spells.find(CALL_STORM);
        var volley = (ScriptedSpell) Spells.find(BONE_VOLLEY);
        var curse = (ScriptedSpell) Spells.find(GRAVE_CURSE);
        var shield = (ScriptedSpell) Spells.find(BONE_SHIELD);
        check(h, storm.isImbuable() && volley.isImbuable() && shield.isImbuable(), "every chant is imbuable unless it says otherwise");
        check(h, storm.imbueCost() == 2 && volley.imbueCost() == 3 && curse.imbueCost() == 4 && shield.imbueCost() == 4,
                ".imbueCost: 2 / 3 / default 4 / default 4, got " + storm.imbueCost() + "/" + volley.imbueCost() + "/" + curse.imbueCost() + "/" + shield.imbueCost());
        check(h, curse.protectionCost() == 1 && shield.protectionCost() == 2 && storm.protectionCost() == 2,
                ".protectionCost: 1 / default 2 / default 2, got " + curse.protectionCost() + "/" + shield.protectionCost() + "/" + storm.protectionCost());
        var whisperScroll = scroll(h, HOLLOW_WHISPER);
        check(h, worktable(h, new ItemStack(Items.IRON_SWORD), whisperScroll, 4).isEmpty(), "the worktable refuses a .notImbuable() chant's scroll even with 4 shards");
        // default protectionCost 2 (bone_shield sets none): one shard is short
        var boots = protectionPiece(Items.DIAMOND_BOOTS, 1);
        check(h, worktable(h, boots, scroll(h, BONE_SHIELD), 1).isEmpty(), "bone_shield binds for the default 2 shards: 1 is short");
        var bound = worktable(h, boots, scroll(h, BONE_SHIELD), 2);
        check(h, BONE_SHIELD.equals(ImbueNbt.protectionChant(bound)) && APOSTLE.equals(ImbueNbt.protectionDeity(bound)), "2 shards bind bone_shield, got " + bound);
        h.succeed();
    }

    /** Scripted imbue/protect schema forms: chant+tag (shards omitted), chant+item, chant alone (dark/recipes.js), plus the generic pair. */
    private static void imbueRecipeForms(GameTestHelper h) {
        var recipes = new ArrayList<ImbueRecipe>();
        for (WorktableRecipe r : h.getLevel().getRecipeManager().getAllRecipesFor(EidolonRecipes.WORKTABLE_TYPE.get()))
            if (r instanceof ImbueRecipe ir) recipes.add(ir);
        check(h, recipes.stream().anyMatch(r -> r.mode() == ImbueRecipe.Mode.IMBUE && r.chant() == null), "the generic imbue recipe is loaded");
        check(h, recipes.stream().anyMatch(r -> r.mode() == ImbueRecipe.Mode.PROTECT && r.chant() == null), "the generic protect recipe is loaded");
        for (var want : List.of(CALL_STORM, GRAVE_CURSE, BONE_SHIELD, SHADOW_BOLT, DARK_REBUKE))
            check(h, recipes.stream().anyMatch(r -> r.mode() == ImbueRecipe.Mode.IMBUE && want.equals(r.chant())), "a scripted imbue recipe for " + want + " is loaded"
                    + (DARK_REBUKE.equals(want) ? " (the chant-only form: imbue(chant) with the weapon left out must load)" : ""));
        for (var want : List.of(GRAVE_CURSE, DARK_REBUKE))
            check(h, recipes.stream().anyMatch(r -> r.mode() == ImbueRecipe.Mode.PROTECT && want.equals(r.chant())), "a scripted protect recipe for " + want + " is loaded");
        var storm = recipes.stream().filter(r -> CALL_STORM.equals(r.chant())).findFirst().orElseThrow();
        check(h, storm.getId().getPath().contains("call_storm") && storm.getId().getPath().contains("golden_sword"), "the recipe id names chant and weapon, got " + storm.getId());
        check(h, storm.getSerializer() == ImbueRecipe.IMBUE.get(), "imbue recipes use the imbue serializer");

        // chant + '#minecraft:axes', shards left out: the chant's own cost (shadow_bolt: 4); axes take only that chant
        var axe = new ItemStack(Items.IRON_AXE);
        check(h, worktable(h, axe, scroll(h, SHADOW_BOLT), 3).isEmpty(), "shards omitted = the chant's own cost: 3 shards are short of shadow_bolt's 4");
        check(h, ImbueNbt.chants(worktable(h, axe, scroll(h, SHADOW_BOLT), 4)).equals(List.of(SHADOW_BOLT)), "an axe takes shadow_bolt for 4 shards");
        check(h, worktable(h, axe, scroll(h, CALL_STORM), 4).isEmpty(), "axes are pinned to shadow_bolt: call_storm's scroll does nothing");
        check(h, ImbueNbt.chants(worktable(h, new ItemStack(Items.IRON_SWORD), scroll(h, SHADOW_BOLT), 4)).equals(List.of(SHADOW_BOLT)), "a sword (not named by that recipe) still uses the generic recipe");
        // chant + item, protect: the diamond helmet takes only dark_rebuke (1 shard = its protectionCost)
        var helmet = protectionPiece(Items.DIAMOND_HELMET, 1);
        var helmetOut = worktable(h, helmet, scroll(h, DARK_REBUKE), 1);
        check(h, DARK_REBUKE.equals(ImbueNbt.protectionChant(helmetOut)) && THE_DARK.equals(ImbueNbt.protectionDeity(helmetOut)), "the helmet binds dark_rebuke to the Dark for 1 shard, got " + helmetOut);
        check(h, worktable(h, helmet, scroll(h, GRAVE_CURSE), 4).isEmpty(), "the helmet is pinned to dark_rebuke: grave_curse does nothing");
        var bootsOut = worktable(h, protectionPiece(Items.DIAMOND_BOOTS, 1), scroll(h, DARK_REBUKE), 1);
        check(h, DARK_REBUKE.equals(ImbueNbt.protectionChant(bootsOut)), "boots (not named) use the generic protect recipe for dark_rebuke");
        h.succeed();
    }

    // ---- config ----

    private static void imbueConfigMaxChants(GameTestHelper h) {
        var p = EUGameTests.player(h);
        int old = EUConfig.MAX_IMBUED_CHANTS.get();
        try {
            EUGameTests.cfg(EUConfig.MAX_IMBUED_CHANTS, 3);
            var one = worktable(h, new ItemStack(Items.IRON_SWORD), scroll(h, CALL_STORM), 2);
            var two = worktable(h, one, scroll(h, BONE_VOLLEY), 3);
            check(h, ImbueNbt.chants(two).equals(List.of(CALL_STORM, BONE_VOLLEY)), "maxImbuedChants 3: a second chant is added at the table, got " + ImbueNbt.chants(two));
            check(h, worktable(h, two, scroll(h, CALL_STORM), 4).isEmpty(), "the same chant twice is still refused");
            var three = worktable(h, two, scroll(h, BONE_SHIELD), 4);
            check(h, ImbueNbt.chants(three).equals(List.of(CALL_STORM, BONE_VOLLEY, BONE_SHIELD)), "a third chant fits, got " + ImbueNbt.chants(three));
            var frost = Spells.FROST_CHANT.getRegistryName();
            check(h, worktable(h, three, scroll(h, frost), 4).isEmpty(), "a fourth chant: the weapon is full");
            check(h, !EUApi.imbued(three.copy()).imbue(frost.toString()), "imbue() refuses a fourth chant too");
            var seen = new ArrayList<ResourceLocation>();
            for (int i = 0; i < 3; i++) {
                ImbueCasting.cycleImbued(p, three);
                seen.add(ImbueNbt.activeChant(three));
            }
            check(h, seen.equals(List.of(BONE_VOLLEY, BONE_SHIELD, CALL_STORM)), "cycling walks all three and wraps, got " + seen);
            EUGameTests.cfg(EUConfig.MAX_IMBUED_CHANTS, 1);
            check(h, !ImbueNbt.imbue(two.copy(), BONE_SHIELD), "lowered below the chants a weapon already carries: nothing more is added");
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.MAX_IMBUED_CHANTS, old);
            EUGameTests.leave(p);
        }
    }

    private static void imbueConfigShardsDefault(GameTestHelper h) {
        int old = EUConfig.IMBUE_SHARDS_DEFAULT.get();
        try {
            var frost = Spells.FROST_CHANT.getRegistryName();
            var scroll = scroll(h, frost);
            var sword = new ItemStack(Items.IRON_SWORD);
            EUGameTests.cfg(EUConfig.IMBUE_SHARDS_DEFAULT, 2);
            check(h, worktable(h, sword, scroll, 1).isEmpty(), "imbueShardsDefault 2: Eidolon's own frost chant needs 2 shards, 1 is short");
            check(h, ImbueNbt.chants(worktable(h, sword, scroll, 2)).equals(List.of(frost)), "2 shards imbue it");
            EUGameTests.cfg(EUConfig.IMBUE_SHARDS_DEFAULT, 1);
            check(h, ImbueNbt.chants(worktable(h, sword, scroll, 1)).equals(List.of(frost)), "imbueShardsDefault 1: one shard is enough");
            EUGameTests.cfg(EUConfig.IMBUE_SHARDS_DEFAULT, 4);
            check(h, worktable(h, sword, scroll, 3).isEmpty(), "imbueShardsDefault 4: 3 shards are short");
            check(h, ImbueNbt.chants(worktable(h, sword, scroll, 4)).equals(List.of(frost)), "4 shards imbue it");
            EUGameTests.cfg(EUConfig.IMBUE_SHARDS_DEFAULT, 1);
            check(h, worktable(h, sword, scroll(h, CALL_STORM), 1).isEmpty(), "a chant that sets .imbueCost(2) ignores the config default");
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.IMBUE_SHARDS_DEFAULT, old);
        }
    }

    private static void imbueConfigCastCooldown(GameTestHelper h) {
        var p = EUGameTests.player(h);
        var q = EUGameTests.player(h);
        int old = EUConfig.IMBUE_CAST_COOLDOWN_TICKS.get();
        try {
            for (var pl : new ServerPlayer[]{p, q}) {
                pl.setGameMode(GameType.CREATIVE);
                follow(h, pl, 10);
            }
            long now = h.getLevel().getGameTime();
            var swordP = new ItemStack(Items.IRON_SWORD);
            var swordQ = new ItemStack(Items.IRON_SWORD);
            ImbueNbt.imbue(swordP, BONE_SHIELD);
            ImbueNbt.imbue(swordQ, BONE_SHIELD);
            EUGameTests.cfg(EUConfig.IMBUE_CAST_COOLDOWN_TICKS, 0);
            check(h, ImbueCasting.castImbued(p, swordP), "cast with imbueCastCooldownTicks 0");
            check(h, !ImbueNbt.isOnCooldown(swordP, now) && !swordP.getTag().getCompound(EidolonUnchained.MOD_ID).contains("cooldown"), "0: no cooldown at all");
            EUGameTests.cfg(EUConfig.IMBUE_CAST_COOLDOWN_TICKS, 50);
            check(h, ImbueCasting.castImbued(q, swordQ), "cast with imbueCastCooldownTicks 50");
            check(h, Math.abs(ImbueNbt.cooldownRemaining(swordQ, now) - 50) < 0.5, "50: the stack is on a 50-tick cooldown, got " + ImbueNbt.cooldownRemaining(swordQ, now));
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.IMBUE_CAST_COOLDOWN_TICKS, old);
            EUGameTests.leave(p);
            EUGameTests.leave(q);
        }
    }

    private static void imbueHooksAndRightClick(GameTestHelper h) {
        var p = EUGameTests.player(h);
        var oldCast = ImbueCasting.onImbueCast;
        var oldProt = ImbueCasting.onProtection;
        try {
            p.setGameMode(GameType.CREATIVE);
            follow(h, p, 10);
            var level = h.getLevel();
            var sword = new ItemStack(Items.IRON_SWORD);
            ImbueNbt.imbue(sword, BONE_SHIELD);
            p.setItemInHand(InteractionHand.MAIN_HAND, sword);
            var held = p.getMainHandItem();
            // right-click: an imbued weapon swallows the click (the client sends the cast); sneaking keeps the weapon's own use
            var click = new PlayerInteractEvent.RightClickItem(p, InteractionHand.MAIN_HAND);
            MinecraftForge.EVENT_BUS.post(click);
            check(h, click.isCanceled() && click.getCancellationResult() == InteractionResult.SUCCESS, "right-click with an imbued weapon is cancelled (SUCCESS)");
            p.setShiftKeyDown(true);
            click = new PlayerInteractEvent.RightClickItem(p, InteractionHand.MAIN_HAND);
            MinecraftForge.EVENT_BUS.post(click);
            check(h, !click.isCanceled(), "sneak + right-click keeps the weapon's own use");
            p.setShiftKeyDown(false);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            click = new PlayerInteractEvent.RightClickItem(p, InteractionHand.MAIN_HAND);
            MinecraftForge.EVENT_BUS.post(click);
            check(h, !click.isCanceled(), "a plain sword's right-click is untouched");
            p.setItemInHand(InteractionHand.MAIN_HAND, held);

            // onImbueCast: false cancels, true sees the chant
            long now = level.getGameTime();
            ImbueCasting.onImbueCast = (pl, weapon, chant) -> false;
            check(h, !ImbueCasting.castImbued(p, held) && !ImbueNbt.isOnCooldown(held, now) && !PlayerChantState.of(p).isBusy(), "onImbueCast returning false cancels the cast (no cooldown, nothing built)");
            var seen = new ArrayList<ResourceLocation>();
            ImbueCasting.onImbueCast = (pl, weapon, chant) -> {
                seen.add(chant);
                return true;
            };
            check(h, ImbueCasting.castImbued(p, held) && seen.equals(List.of(BONE_SHIELD)), "onImbueCast true: cast goes ahead, the hook saw bone_shield, got " + seen);
            PlayerChantState.of(p).clear(PlayerChantState.ClearReason.PLAYER);
            var ghost = new ItemStack(Items.IRON_SWORD);
            ImbueNbt.imbue(ghost, EUGameTests.rl("eu_examples:no_such_chant"));
            check(h, !ImbueCasting.castImbued(p, ghost) && !ImbueCasting.castImbued(p, new ItemStack(Items.IRON_SWORD)), "an unknown chant and a plain sword cast nothing");
            ImbueCasting.onImbueCast = oldCast;

            // onProtection: false cancels the retaliation, true sees wearer/attacker/piece/chant/level
            var skel = mob(h, EntityType.WITHER_SKELETON, 4, 6);
            skel.setItemSlot(EquipmentSlot.CHEST, bound(Items.DIAMOND_CHESTPLATE, 1));
            var piece = skel.getItemBySlot(EquipmentSlot.CHEST);
            var soul = fillMana(h, skel);
            ImbueCasting.onProtection = (wearer, attacker, pc, chant, lvl) -> false;
            skel.hurt(p.damageSources().playerAttack(p), 1f);
            check(h, !ImbueNbt.isOnCooldown(piece, now) && Math.abs(soul.getMagic() - 100) < EPS, "onProtection false: no retaliation, no cooldown, no mana spent");
            var got = new ArrayList<Object>();
            ImbueCasting.onProtection = (wearer, attacker, pc, chant, lvl) -> {
                got.add(wearer);
                got.add(attacker);
                got.add(chant);
                got.add(lvl);
                return true;
            };
            skel.invulnerableTime = 0;
            skel.hurt(p.damageSources().playerAttack(p), 1f);
            check(h, got.equals(List.of(skel, p, GRAVE_CURSE, 1)), "onProtection true: the hook saw (wearer, attacker, chant, level), got " + got);
            check(h, ImbueNbt.isOnCooldown(piece, now), "and the piece retaliated");
            h.succeed();
        } finally {
            ImbueCasting.onImbueCast = oldCast;
            ImbueCasting.onProtection = oldProt;
            EUGameTests.leave(p);
        }
    }

    /** One hit on a mob wearing a bound piece of {@code level}: the mana share paid and the cooldown set. */
    private static void retaliationPaid(GameTestHelper h, ServerPlayer p, Mob m, EquipmentSlot slot, int level, double shareWant, int cooldownWant, String what) {
        var piece = m.getItemBySlot(slot);
        var soul = fillMana(h, m);
        int cost = (int) Math.ceil(spellCost(h, GRAVE_CURSE) * shareWant);
        long now = h.getLevel().getGameTime();
        m.hurt(p.damageSources().playerAttack(p), 1f);
        check(h, ImbueNbt.isOnCooldown(piece, now) && Math.abs(ImbueNbt.cooldownRemaining(piece, now) - cooldownWant) < 0.5, what + ": a " + cooldownWant + "-tick cooldown on the piece");
        check(h, Math.abs(soul.getMagic() - (100 - cost)) < EPS, what + ": the wearer paid " + cost + " mana, has " + soul.getMagic());
    }

    private static void protectLevelsAndConfig(GameTestHelper h) {
        var p = EUGameTests.player(h);
        var oldShares = EUConfig.PROTECTION_MANA_SHARE.get();
        var oldCools = EUConfig.PROTECTION_COOLDOWN_TICKS.get();
        try {
            p.setGameMode(GameType.SURVIVAL);
            for (int lvl = 2; lvl <= 3; lvl++) {                           // levels II and III with the config as it is (default [1.0, 0.66, 0.33] / [200, 140, 80])
                var m = mob(h, EntityType.WITHER_SKELETON, lvl == 2 ? 2 : 6, 6);
                m.setItemSlot(EquipmentSlot.LEGS, bound(Items.DIAMOND_LEGGINGS, lvl));
                retaliationPaid(h, p, m, EquipmentSlot.LEGS, lvl, share(lvl), cooldown(lvl), "level " + lvl);
            }
            // two pieces: the higher level answers, once per hit
            var both = mob(h, EntityType.WITHER_SKELETON, 4, 6);
            both.setItemSlot(EquipmentSlot.HEAD, bound(Items.DIAMOND_HELMET, 1));
            both.setItemSlot(EquipmentSlot.CHEST, bound(Items.DIAMOND_CHESTPLATE, 3));
            var helmet = both.getItemBySlot(EquipmentSlot.HEAD);
            retaliationPaid(h, p, both, EquipmentSlot.CHEST, 3, share(3), cooldown(3), "highest-level piece");
            check(h, !ImbueNbt.isOnCooldown(helmet, h.getLevel().getGameTime()), "the level I helmet stayed silent: one retaliation per hit");
            // config lists: a short list clamps to its last entry, an empty one means share 1.0 / 100 ticks
            EUGameTests.cfg(EUConfig.PROTECTION_MANA_SHARE, List.of(0.5));
            EUGameTests.cfg(EUConfig.PROTECTION_COOLDOWN_TICKS, List.of(30));
            var short3 = mob(h, EntityType.WITHER_SKELETON, 1, 6);
            short3.setItemSlot(EquipmentSlot.FEET, bound(Items.DIAMOND_BOOTS, 3));
            retaliationPaid(h, p, short3, EquipmentSlot.FEET, 3, 0.5, 30, "one-entry lists, level 3");
            EUGameTests.cfg(EUConfig.PROTECTION_MANA_SHARE, List.of());
            EUGameTests.cfg(EUConfig.PROTECTION_COOLDOWN_TICKS, List.of());
            var empty1 = mob(h, EntityType.WITHER_SKELETON, 3, 6);
            empty1.setItemSlot(EquipmentSlot.FEET, bound(Items.DIAMOND_BOOTS, 1));
            retaliationPaid(h, p, empty1, EquipmentSlot.FEET, 1, 1.0, 100, "empty lists");
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.PROTECTION_MANA_SHARE, oldShares);
            EUGameTests.cfg(EUConfig.PROTECTION_COOLDOWN_TICKS, oldCools);
            EUGameTests.leave(p);
        }
    }

    // ================= remaining options: divine damage =================

    private static void damageNameOption(GameTestHelper h) {
        var radiant = DivineDamages.get(RADIANT);
        check(h, radiant != null && "Holy Radiance".equals(radiant.displayName()), ".name('Holy Radiance') (light/damage.js) is the display name, got " + (radiant == null ? null : radiant.displayName()));
        check(h, "Umbral".equals(DivineDamages.get(UMBRAL).displayName()), "no .name(): the id's path in title case");
        check(h, radiant.name != null && DivineDamages.get(NECROTIC).name == null, "the name is stored only when scripted");
        h.succeed();
    }

    private static void damageMoreMath(GameTestHelper h) {
        var p = EUGameTests.player(h);
        double oldFloor = EUConfig.DIVINE_WEAKNESS_FLOOR.get();
        try {
            follow(h, p, 0);
            var g = golem(h, 4, 6);
            var src = DivineDamages.source(NECROTIC, h.getLevel(), p);
            double mp = magicPower(p);
            var add = AttributeModifier.Operation.ADDITION;
            var base = AttributeModifier.Operation.MULTIPLY_BASE;
            var total = AttributeModifier.Operation.MULTIPLY_TOTAL;
            clear(h, g, p);
            g.getAttribute(attr(h, NECROTIC_RES)).setBaseValue(4);
            expect(h, g, src, 20, 16 * mp, "the attribute's base value is flat resistance");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, -5, add);
            expect(h, g, src, 20, 25 * mp, "flat weakness (-5) adds 5 damage");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, 25, add);
            expect(h, g, src, 20, 0, "flat resistance beyond the hit: no damage, and no healing");
            clear(h, g, p);
            mod(h, p, NECROTIC_DMG, 0.5, total);
            mod(h, p, NECROTIC_DMG, 0.25, base);
            expect(h, g, src, 20, 35 * mp, "percent damage bonuses (MULTIPLY_BASE + MULTIPLY_TOTAL) add up: x1.75");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, 2, add);
            p.getAttribute(attr(h, DIVINE_PEN)).setBaseValue(3);
            expect(h, g, src, 20, 21 * mp, "a penetration base value of 3 flat beats 2 flat resistance by 1");
            clear(h, g, p);
            mod(h, g, NECROTIC_RES, -3, base);                              // 300% weakness
            EUGameTests.cfg(EUConfig.DIVINE_WEAKNESS_FLOOR, -0.5);
            expect(h, g, src, 20, 30 * mp, "weaknessFloor -0.5: a 300% weakness amplifies by 50% at most");
            EUGameTests.cfg(EUConfig.DIVINE_WEAKNESS_FLOOR, 0.0);
            expect(h, g, src, 20, 20 * mp, "weaknessFloor 0: weakness cannot amplify at all");
            EUGameTests.cfg(EUConfig.DIVINE_WEAKNESS_FLOOR, -10.0);
            expect(h, g, src, 20, 80 * mp, "weaknessFloor -10: the full 300% weakness counts (x4)");
            clear(h, g, p);
            h.succeed();
        } finally {
            EUGameTests.cfg(EUConfig.DIVINE_WEAKNESS_FLOOR, oldFloor);
            EUGameTests.leave(p);
        }
    }

    private static void damageDebugReadout(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            follow(h, p, 0);
            var g = golem(h, 4, 6);
            clear(h, g, p);
            var src = DivineDamages.source(NECROTIC, h.getLevel(), p);
            double mp = magicPower(p);
            EUGameTests.told(p);
            check(h, DivineDamages.toggleDebug(p), "toggleDebug turns the readout on (true)");
            expect(h, g, src, 20, 20 * mp, "the readout does not change the damage");
            var lines = EUGameTests.told(p);
            check(h, lines.stream().anyMatch(l -> l.contains("necrotic") && l.contains("devotion") && l.contains("hp)")), "the attacker got a readout line, got " + lines);
            check(h, !DivineDamages.toggleDebug(p), "toggling again turns it off (false)");
            expect(h, g, src, 20, 20 * mp, "damage unchanged");
            check(h, EUGameTests.told(p).isEmpty(), "off: no more readout lines");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    /** DivineDamages.points and the devotion fallbacks: no throw leaks, a negative curve clamps to 0. */
    private static void damageCurve(GameTestHelper h) {
        var c = DivineDamages.points(new double[][]{{100, 2.0}, {0, 1.0}, {25, 1.15}});           // unsorted on purpose
        double[][] want = {{-5, 1.0}, {0, 1.0}, {12.5, 1.075}, {25, 1.15}, {62.5, 1.575}, {100, 2.0}, {500, 2.0}};
        for (var w : want) check(h, Math.abs(c.at(w[0]) - w[1]) < 1e-9, "curve at " + w[0] + ": expected " + w[1] + ", got " + c.at(w[0]));
        var one = DivineDamages.points(new double[][]{{5, 3.0}});
        check(h, one.at(-1) == 3.0 && one.at(5) == 3.0 && one.at(50) == 3.0, "a single point is a constant");
        var p = EUGameTests.player(h);
        try {
            follow(h, p, 0);
            var g = golem(h, 4, 6);
            var src = DivineDamages.source(NECROTIC, h.getLevel(), p);
            double mp = magicPower(p);
            clear(h, g, p);
            DivineDamages.setCurve(APOSTLE, rep -> {
                throw new IllegalStateException("scripted curve bug");
            });
            expect(h, g, src, 20, 20 * mp, "a curve that throws falls back to x1");
            DivineDamages.setCurve(APOSTLE, rep -> -5);
            expect(h, g, src, 20, 0, "a negative devotion is clamped to 0: the hit does nothing");
            DivineDamages.setCurve(APOSTLE, rep -> 3.0);
            expect(h, g, src, 20, 60 * mp, "a custom curve (x3) applies");
            h.succeed();
        } finally {
            DivineDamages.setCurve(APOSTLE, DivineDamages.points(new double[][]{{0, 1.0}, {25, 1.15}, {100, 2.0}}));   // deity.js
            EUGameTests.leave(p);
        }
    }

    /** EidolonUnchained.damageSource(type, attacker | level), the scripts' way to make divine hits. */
    private static void damageBindingSource(GameTestHelper h) {
        var p = EUGameTests.player(h);
        try {
            var level = h.getLevel();
            var s = EUBinding.INSTANCE.damageSource("eu_examples:necrotic", p);
            check(h, s.is(key(NECROTIC)) && s.getEntity() == p, "damageSource(id, attacker) carries type and attacker");
            var env = EUBinding.INSTANCE.damageSource("eu_examples:necrotic", level);
            check(h, env.is(key(NECROTIC)) && env.getEntity() == null, "damageSource(id, level) has no attacker");
            check(h, EUBinding.INSTANCE.damageSource("minecraft:magic", p).is(DamageTypes.MAGIC), "any damage type id works, not only divine ones");
            for (var bad : new String[]{"eu_examples:no_such_damage", "eu_examples:Bad Id", "", "necrotic"}) {
                try {
                    EUBinding.INSTANCE.damageSource(bad, p);
                    h.fail("damageSource('" + bad + "') must throw");
                } catch (IllegalArgumentException expected) {
                    // unknown / invalid / blank / a bare path (this mod's namespace has no such damage)
                }
            }
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void damageQueueHit(GameTestHelper h) {
        var p = EUGameTests.player(h);
        boolean handedOff = false;
        try {
            follow(h, p, 0);
            var g = golem(h, 4, 6);
            clear(h, g, p);
            float full = g.getHealth();
            DivineDamages.queueHit(g, p, NECROTIC, 5f);
            DivineDamages.queueHit(g, p, NECROTIC, 0f);                                  // ignored: nothing to deal
            DivineDamages.queueHit(g, p, EUGameTests.rl("eu_examples:no_such_damage"), 5f);   // ignored: not a declared divine damage
            check(h, g.getHealth() == full, "a queued hit is not dealt before the tick ends");
            h.runAfterDelay(3, () -> {
                try {
                    check(h, Math.abs(full - g.getHealth() - 5 * magicPower(p)) < EPS, "exactly the one valid queued hit (5 necrotic) landed, lost " + (full - g.getHealth()));
                    check(h, g.getLastDamageSource() != null && g.getLastDamageSource().is(key(NECROTIC)) && g.getLastDamageSource().getEntity() == p, "it was necrotic, caused by the attacker");
                    h.succeed();
                } finally {
                    EUGameTests.leave(p);
                }
            });
            handedOff = true;
        } finally {
            if (!handedOff) EUGameTests.leave(p);
        }
    }

    // ================= remaining options: hexblades =================

    private static void hexbladeOnHitAndWhileHeld(GameTestHelper h) {
        var hb = blade(h);
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            var level = h.getLevel();
            var stack = new ItemStack(hb);
            check(h, hb.setAwakened(stack, p, true), "awakened");
            var g = golem(h, 4, 6);
            hb.hurtEnemy(stack, g, p);
            var wither = g.getEffect(MobEffects.WITHER);
            check(h, wither != null && wither.getAmplifier() == 0 && wither.getDuration() > 50 && wither.getDuration() <= 60, ".onHit: an awakened hit withers the target (60 ticks, level I), got " + wither);
            g.removeAllEffects();
            check(h, hb.setAwakened(stack, p, false), "asleep again");
            hb.hurtEnemy(stack, g, p);
            check(h, !g.hasEffect(MobEffects.WITHER), ".onHit still ran, but awakened was false: no wither");

            check(h, hb.setAwakened(stack, p, true), "awakened again");
            p.removeAllEffects();
            p.tickCount = 40;
            stack.inventoryTick(level, p, 0, true);
            var speed = p.getEffect(MobEffects.MOVEMENT_SPEED);
            check(h, speed != null && speed.getAmplifier() == 0 && speed.getDuration() > 40, ".whileHeld: awakened, selected, age % 40 == 0 gives Speed I, got " + speed);
            p.removeAllEffects();
            p.tickCount = 41;
            stack.inventoryTick(level, p, 0, true);
            check(h, !p.hasEffect(MobEffects.MOVEMENT_SPEED), "age 41: the script does nothing");
            p.tickCount = 40;
            stack.inventoryTick(level, p, 0, false);
            check(h, !p.hasEffect(MobEffects.MOVEMENT_SPEED), "not selected and not in the off hand: whileHeld does not run");
            p.setItemInHand(InteractionHand.OFF_HAND, stack);
            var off = p.getOffhandItem();
            off.inventoryTick(level, p, 0, false);
            check(h, p.hasEffect(MobEffects.MOVEMENT_SPEED), "held in the off hand: whileHeld runs");
            p.removeAllEffects();
            check(h, hb.setAwakened(off, p, false), "asleep");
            off.inventoryTick(level, p, 0, true);
            check(h, !p.hasEffect(MobEffects.MOVEMENT_SPEED), "dormant: the script's awakened flag is false, no Speed");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    private static void hexbladePatronRevoked(GameTestHelper h) {
        var hb = blade(h);
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            var stack = new ItemStack(hb);
            check(h, hb.setAwakened(stack, p, true), "awakened");
            check(h, Patrons.revoke(p, APOSTLE, 0).contains(APOSTLE), "the pledge to the Apostle is revoked");
            stack.inventoryTick(h.getLevel(), p, 0, true);
            check(h, !HexbladeItem.isAwakened(stack), "D47.7: patron revoked, the next tick puts the blade to sleep");
            check(h, !hb.setAwakened(stack, p, true) && !HexbladeItem.isAwakened(stack), "and it will not awaken again");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    /** eu_examples:hollow_blade (hexblade.js): the options bone_blade leaves alone. */
    /**
     * An awakened blade lights its holder (a minecraft:light block in air at head/feet/above): never over another block, moves with
     * the holder, and is gone once nothing keeps the blade awake in hand: unheld, dropped item discarded, logout.
     */
    private static void hexbladeLight(GameTestHelper h) {
        var hb = blade(h);
        var p = EUGameTests.player(h);
        var stack = new ItemStack(hb);
        p.setGameMode(GameType.SURVIVAL);
        follow(h, p, 10);
        check(h, hb.setAwakened(stack, p, true), "awakened");
        var home = h.absolutePos(new BlockPos(4, 1, 4)).above();       // the player's head block
        var away = h.absolutePos(new BlockPos(1, 1, 1));
        var dropAt = h.absolutePos(new BlockPos(7, 1, 7));
        var uuid = p.getUUID();
        Runnable hold = () -> hb.wielderTick(stack, p, true);
        h.runAtTickTime(1, () -> {
            h.getLevel().setBlock(home, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            hold.run();
            check(h, h.getLevel().getBlockState(home).is(net.minecraft.world.level.block.Blocks.STONE), "a block at the head is never replaced");
            var lit = com.bluelotuscoding.eidolonunchained.hexblade.HexbladeLight.lightOf(uuid);
            check(h, lit != null && lit.equals(home.below()) && h.getLevel().getBlockState(lit).is(net.minecraft.world.level.block.Blocks.LIGHT), "the light goes to the free feet block instead, got " + lit);
            var drop = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), dropAt.getX() + 0.5, dropAt.getY(), dropAt.getZ() + 0.5, stack.copy());
            h.getLevel().addFreshEntity(drop);
            h.runAtTickTime(4, drop::discard);                           // the dropped awakened blade lights its spot until it is gone
            h.runAtTickTime(2, () -> check(h, com.bluelotuscoding.eidolonunchained.hexblade.HexbladeLight.lightOf(drop.getUUID()) != null, "a dropped awakened blade lights its spot"));
        });
        h.runAtTickTime(2, () -> {
            hold.run();
            check(h, com.bluelotuscoding.eidolonunchained.hexblade.HexbladeLight.lightOf(uuid) != null, "still lit");
        });
        h.runAtTickTime(3, () -> {
            h.getLevel().setBlock(home, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            p.teleportTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
            hold.run();
            var lit = com.bluelotuscoding.eidolonunchained.hexblade.HexbladeLight.lightOf(uuid);
            check(h, lit != null && h.getLevel().getBlockState(lit).is(net.minecraft.world.level.block.Blocks.LIGHT) && lit.distSqr(home) > 4, "the light moved with the holder, got " + lit);
            check(h, h.getLevel().getBlockState(home.below()).isAir(), "the old light block is gone");
        });
        h.runAtTickTime(4, hold);
        h.runAtTickTime(6 + com.bluelotuscoding.eidolonunchained.hexblade.HexbladeLight.LEVEL, () -> {   // longer than a full fade without the blade held awake
            check(h, com.bluelotuscoding.eidolonunchained.hexblade.HexbladeLight.lightOf(uuid) == null, "the light has faded out once the blade is not kept awake in hand");
            check(h, h.getLevel().getBlockState(away).isAir() && h.getLevel().getBlockState(away.above()).isAir(), "no light block is left where the holder stood");
            check(h, h.getLevel().getBlockState(dropAt).isAir() && h.getLevel().getBlockState(dropAt.above()).isAir(), "no light block is left where the dropped blade was");
            hold.run();
            var lit = com.bluelotuscoding.eidolonunchained.hexblade.HexbladeLight.lightOf(uuid);
            check(h, lit != null, "lit again when held awake again");
            EUGameTests.leave(p);                                       // logout
            check(h, com.bluelotuscoding.eidolonunchained.hexblade.HexbladeLight.lightOf(uuid) == null && h.getLevel().getBlockState(lit).isAir(), "logging out removes the light at once");
            h.succeed();
        });
    }

    /** A blade's energy colour: its own, else its god's declared pair, else the god's signature colour, else the teal default. */
    private static void hexbladeEnergyColour(GameTestHelper h) {
        var teal = new com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors.Pair(0x6FF5D8, 0x1A7366);
        var hollow = (HexbladeItem) item(h, HOLLOW_BLADE);
        check(h, hollow.energyColor().equals(teal), "the Apostle's blade takes the Apostle's declared teal, got " + hollow.energyColor());
        var light = com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors.of(EUGameTests.rl("eidolon:light"), null);
        check(h, light.core() == 0xFFE675 && light.edge() == 0xD7A33A, "the Light's energy is gold #FFE675 over #D7A33A, got " + light);
        var own = new com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors.Pair(0x123456, 0x654321);
        check(h, com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors.of(EUGameTests.rl("eidolon:light"), own).equals(own), "a blade's own colour beats its god's");
        var dark = elucent.eidolon.common.deity.Deities.find(EUGameTests.rl("eidolon:dark"));
        var derived = com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors.of(EUGameTests.rl("eidolon:dark"), null);
        check(h, dark != null && derived.core() == ((Math.round(dark.getRed() * 255) << 16) | (Math.round(dark.getGreen() * 255) << 8) | Math.round(dark.getBlue() * 255)),
                "a god with no declared energy colour gives its signature colour as the core, got " + derived);
        check(h, com.bluelotuscoding.eidolonunchained.hexblade.EnergyColors.of(EUGameTests.rl("nobody:nothing"), null).equals(teal), "an unknown god falls back to the default teal");
        h.succeed();
    }

    private static void hexbladeHollowOptions(GameTestHelper h) {
        var item = item(h, HOLLOW_BLADE);
        check(h, item instanceof HexbladeItem, "the Hollow Blade is a scripted hexblade");
        var hb = (HexbladeItem) item;
        var s = hb.settings();
        check(h, s.divineDamage == null && s.elementalRatio == 0 && !s.noInvulnerabilityFrames && !s.talkOnAwaken && s.geoModel == null, "divineDamage unset, elementalRatio 0, noInvulnerabilityFrames false, talkOnAwaken false, no geoModel");
        check(h, s.textColor == 0x112233, ".textColor(0x112233), got " + Integer.toHexString(s.textColor));
        check(h, s.rechargePerTick == 5 && s.drainPerTick == 2 && s.hitEnergy == 10, "energy defaults 5 / 2 / 10, got " + s.rechargePerTick + "/" + s.drainPerTick + "/" + s.hitEnergy);
        check(h, s.flavor.size() == 1 && "Light as a ribcage.".equals(s.flavor.get(0).getString()), ".flavor line kept, got " + s.flavor);
        check(h, s.awakenedTooltip.size() == 1 && s.awakenedTooltip.get(0).getString().startsWith("Awakened, it hits no harder"), ".awakenedTooltip line kept, got " + s.awakenedTooltip);
        check(h, s.dialogue.equals(List.of("Hollow things do not speak.")), ".dialogue kept, got " + s.dialogue);
        check(h, HOLLOW_BLADE.getPath().equals("hollow_blade") && APOSTLE.equals(hb.deity()), "bound to the Apostle");
        check(h, hb.getMaxDamage(new ItemStack(hb)) == 1250, "the default energy pool is 1250");
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            double rep = EUGameTests.reputation(p, APOSTLE);
            var stack = new ItemStack(hb);
            EUGameTests.told(p);
            check(h, hb.setAwakened(stack, p, true), "awakens for a follower");
            check(h, EUGameTests.told(p).stream().noneMatch(l -> l.contains("Hollow things do not speak.")), "talkOnAwaken(false): the blade stays silent when it awakens");
            check(h, HexbladeItem.elementalPower(stack) == 0f, "elementalRatio(0): no elemental power, got " + HexbladeItem.elementalPower(stack));
            check(h, Math.abs(HexbladeItem.awakenedDamage(stack) - rep / 10) < EPS && HexbladeItem.awakenedSpeed(stack) == 0, "default awakenedDamage = devotion / 10, awakenedSpeed 0");
            check(h, Math.abs(hb.awakenedBonus(stack) - HexbladeItem.awakenedDamage(stack)) < EPS, "elementalRatio(0): the bonus is the awakened damage only");
            check(h, NECROTIC.equals(hb.awakenedDivineDamage(stack)), "no .divineDamage: awakened hits deal the bound god's divine damage (necrotic), got " + hb.awakenedDivineDamage(stack));
            hb.talk(p);
            check(h, EUGameTests.told(p).stream().anyMatch(l -> l.contains("Hollow things do not speak.")), "an explicit talk() still speaks");
            var g = golem(h, 4, 6);
            g.invulnerableTime = 15;
            hb.hurtEnemy(stack, g, p);
            check(h, g.invulnerableTime == 15, "noInvulnerabilityFrames(false): the target keeps its invulnerability frames");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    /** eu_examples:first_grave_blade (hexblade.js): the Apostle's soul blade exists, has its geo model and bladeFx, and awakens. */
    private static void hexbladeFirstGrave(GameTestHelper h) {
        var it = item(h, EUGameTests.rl("eu_examples:first_grave_blade"));
        check(h, it instanceof HexbladeItem, "eu_examples:first_grave_blade is a hexblade, got " + it);
        var hb = (HexbladeItem) it;
        check(h, hb.settings().geoModel != null && "eu_examples:first_grave_blade".equals(hb.settings().geoModel.toString()), "geoModel eu_examples:first_grave_blade");
        check(h, hb.bladeFx() != null && "eu_examples:first_grave_energy".equals(hb.bladeFx().toString()), "bladeFx eu_examples:first_grave_energy, got " + hb.bladeFx());
        check(h, "eu_examples:apostle_of_the_soul_deity".equals(String.valueOf(hb.settings().deity)), "the Apostle's blade");
        var stack = new ItemStack(hb);
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            check(h, hb.setAwakened(stack, p, true) && HexbladeItem.isAwakened(stack), "awakened");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    /** bone_blade's tier / attackDamageBaseline / speedBaseline / maxDamage / geoModel, awakened speed, other slots. */
    private static void hexbladeBaseStats(GameTestHelper h) {
        var hb = blade(h);
        var stack = new ItemStack(hb);
        check(h, Math.abs(attack(hb, stack) - (4 + hb.getTier().getAttackDamageBonus())) < EPS, "dormant attack = attackDamageBaseline(4) + tier bonus, got " + attack(hb, stack));
        check(h, Math.abs(speed(hb, stack) - -2.4) < 0.001, "dormant speed = speedBaseline(-2.4), got " + speed(hb, stack));
        check(h, hb.getMaxDamage(stack) == 1250 && !hb.isRepairable(stack), "maxDamage 1250 (the energy pool), not repairable");
        check(h, hb.settings().geoModel != null && "eu_examples:bone_blade".equals(hb.settings().geoModel.toString()), "geoModel eu_examples:bone_blade");
        check(h, hb.wispBlade(), "the Bone Blade's approved look (2026-12-02): soul flames from .bladeFx('eu_examples:bone_blade_energy')");
        check(h, item(h, EUGameTests.rl("eu_examples:sun_blade")) instanceof HexbladeItem sun && sun.wispBlade(), "the Sun Blade sets .wispBlade(true)");
        check(h, item(h, EUGameTests.rl("eu_examples:sculkbrand")) instanceof HexbladeItem sk && sk.wispBlade()
                && "eu_examples:eldritch_deity".equals(String.valueOf(sk.settings().deity)), "the Sculkbrand is the Eldritch Deity's wisp blade");
        check(h, hb.getAttributeModifiers(EquipmentSlot.OFFHAND, stack).isEmpty() && hb.getAttributeModifiers(EquipmentSlot.HEAD, stack).isEmpty(), "only the main hand carries the weapon's attributes");
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            check(h, hb.setAwakened(stack, p, true), "awakened");
            check(h, Math.abs(speed(hb, stack) - (-2.4 + 0.2)) < 0.001, "awakened speed = baseline + awakenedSpeed(0.2), got " + speed(hb, stack));
            check(h, !hb.shouldCauseReequipAnimation(stack, new ItemStack(hb), false) && hb.shouldCauseReequipAnimation(stack, new ItemStack(Items.IRON_SWORD), false), "awakening does not replay the equip animation");
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    /** EidolonUnchained.hexblade(stack) on scripted, plain and (when loaded) Hexblades Renewed blades. */
    private static void hexbladeHelperApi(GameTestHelper h) {
        var hb = blade(h);
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            double rep = EUGameTests.reputation(p, APOSTLE);
            var stack = new ItemStack(hb);
            var hx = EUApi.hexblade(stack);
            check(h, hx.isHexblade() && hx.isScripted() && !hx.isAwakened() && hx.elementalPower() == 0 && hx.awakenedDamage() == 0, "a dormant scripted blade");
            check(h, APOSTLE.toString().equals(hx.deity()), "deity() is the Apostle, got " + hx.deity());
            EUGameTests.told(p);
            check(h, hx.setAwakened(p, true) && hx.isAwakened(), "setAwakened(player, true) awakens it");
            check(h, Math.abs(hx.elementalPower() - rep / 10) < EPS && Math.abs(hx.awakenedDamage() - (2 + rep / 10)) < EPS, "elementalPower / awakenedDamage read the stack, got " + hx.elementalPower() + " / " + hx.awakenedDamage());
            check(h, EUGameTests.told(p).stream().anyMatch(hb.settings().dialogue::contains), "awakening spoke a line");
            hx.talk(p);
            check(h, EUGameTests.told(p).stream().anyMatch(hb.settings().dialogue::contains), "talk(player) speaks a line");
            check(h, hx.setAwakened(p, false) && !hx.isAwakened(), "setAwakened(player, false) puts it to sleep");
            stack.setDamageValue(5);
            check(h, !hx.setAwakened(p, true), "an uncharged blade does not awaken");
            for (var plain : new ItemStack[]{new ItemStack(Items.IRON_SWORD), ItemStack.EMPTY, null}) {
                var ph = EUApi.hexblade(plain);
                check(h, !ph.isHexblade() && !ph.isScripted() && !ph.isAwakened() && ph.elementalPower() == 0 && ph.awakenedDamage() == 0 && ph.deity() == null && !ph.setAwakened(p, true), "a non-hexblade reads as nothing (" + plain + ")");
                ph.talk(p);
            }
            check(h, EUBinding.INSTANCE.hexbladesLoaded() == HexbladeHelper.hexbladesLoaded(), "hexbladesLoaded() agrees with the helper");

            if (HexbladeHelper.hexbladesLoaded()) {                                   // Hexblades Renewed's own blades through the same helper
                Class<?> iface;
                try {
                    iface = Class.forName("alexthw.hexblades.common.items.IHexblade");
                } catch (ClassNotFoundException e) {
                    h.fail("Hexblades Renewed is loaded but its IHexblade is missing");
                    return;
                }
                net.minecraft.world.item.Item found = null;
                for (var it : ForgeRegistries.ITEMS) if (iface.isInstance(it)) {
                    found = it;
                    break;
                }
                check(h, found != null, "Hexblades Renewed registers at least one IHexblade item");
                var mod = new ItemStack(found);
                var mh = EUApi.hexblade(mod);
                check(h, mh.isHexblade() && !mh.isScripted() && !mh.isAwakened() && mh.elementalPower() == 0, "a Hexblades Renewed blade reads as a hexblade, dormant");
                check(h, HexbladeHelper.HEXBLADES_DEITY.toString().equals(mh.deity()), "its deity is hexblades:blade, got " + mh.deity());
                mod.getOrCreateTag().putBoolean("awakened", true);
                mod.getOrCreateTag().putFloat("hexElementalDamage", 3.5f);
                mod.getOrCreateTag().putDouble("hexSwordDamage", 2.25);
                check(h, mh.isAwakened() && Math.abs(mh.elementalPower() - 3.5) < EPS && Math.abs(mh.awakenedDamage() - 2.25) < EPS, "the helper reads awakened / hexElementalDamage / hexSwordDamage");
                try {                                                                  // cross-check against the mod's own IHexblade methods
                    var stackClass = ItemStack.class;
                    boolean awakened = (boolean) iface.getMethod("getAwakened", stackClass).invoke(found, mod);
                    float elemental = (float) iface.getMethod("getElementalPower", stackClass).invoke(found, mod);
                    double attack = (double) iface.getMethod("getAttackPower", stackClass).invoke(found, mod);
                    check(h, awakened == mh.isAwakened() && Math.abs(elemental - mh.elementalPower()) < EPS && Math.abs(attack - mh.awakenedDamage()) < EPS,
                            "the helper agrees with IHexblade (" + awakened + ", " + elemental + ", " + attack + ")");
                } catch (ReflectiveOperationException e) {
                    h.fail("cannot call IHexblade: " + e);
                }
                check(h, !mh.setAwakened(p, false), "EU cannot put a Hexblades Renewed blade to sleep: setAwakened is false");
            }
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    /** A mob wielding an awakened divine blade: a follower's hit becomes divine, a non-follower's stays physical. */
    private static void hexbladeMobWielder(GameTestHelper h) {
        var hb = blade(h);
        var p = EUGameTests.player(h);
        boolean handedOff = false;
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            var stack = new ItemStack(hb);
            check(h, hb.setAwakened(stack, p, true), "awakened");
            var skel = mob(h, EntityType.WITHER_SKELETON, 6, 6);
            var zombie = mob(h, EntityType.ZOMBIE, 1, 6);
            skel.setItemSlot(EquipmentSlot.MAINHAND, stack.copy());
            zombie.setItemSlot(EquipmentSlot.MAINHAND, stack.copy());
            check(h, Patrons.isFollower(skel, APOSTLE) && !Patrons.isFollower(zombie, APOSTLE), "the wither skeleton follows the Apostle, the zombie does not");
            var g = golem(h, 2, 6);
            var g2 = golem(h, 4, 6);
            clear(h, g, g2);
            float full = g.getHealth(), full2 = g2.getHealth();
            g.hurt(skel.damageSources().mobAttack(skel), 6f);
            g2.hurt(zombie.damageSources().mobAttack(zombie), 6f);
            check(h, g.getHealth() == full, "the follower's physical hit is replaced (cancelled, queued as divine)");
            check(h, Math.abs(full2 - g2.getHealth() - 6) < EPS && g2.getLastDamageSource().is(DamageTypes.MOB_ATTACK), "the non-follower's awakened blade hits as plain physical, lost " + (full2 - g2.getHealth()));
            h.runAfterDelay(3, () -> {
                try {
                    check(h, Math.abs(full - g.getHealth() - 6 * magicPower(skel)) < EPS, "the follower's whole hit came back as necrotic (no devotion for mobs), lost " + (full - g.getHealth()));
                    check(h, g.getLastDamageSource() != null && g.getLastDamageSource().is(key(NECROTIC)) && g.getLastDamageSource().getEntity() == skel, "necrotic, caused by the skeleton");
                    h.succeed();
                } finally {
                    EUGameTests.leave(p);
                }
            });
            handedOff = true;
        } finally {
            if (!handedOff) EUGameTests.leave(p);
        }
    }

    // ---- mobs wield hexblades (Wave C step 10) ----

    private static final ResourceLocation BLADE_WIELDER = EUGameTests.rl("eu_examples:blade_wielder");   // hexblade.js: .devotion(60), no chants

    /** A mob's devotion: the entity's own NBT, else its profile's .devotion, but a thrall of a player uses that player's reputation. */
    private static void hexbladeMobDevotion(GameTestHelper h) {
        var hb = blade(h);
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            var profile = CasterProfile.find(BLADE_WIELDER);
            check(h, profile != null && profile.devotion == 60 && profile.spells.isEmpty(), "eu_examples:blade_wielder: devotion 60 and no chants, got " + (profile == null ? null : profile.devotion + "/" + profile.spells));
            check(h, new CasterProfile(BLADE_WIELDER).devotion == 0, "the default devotion is 0");
            var skel = mob(h, EntityType.WITHER_SKELETON, 6, 6);
            check(h, hb.devotion(skel) == 0, "a mob with no profile and no owner has devotion 0, got " + hb.devotion(skel));

            CasterProfileResolver.setEntityProfile(skel, BLADE_WIELDER);
            check(h, MobCasting.refresh(skel) == null && CasterProfileResolver.cached(skel) == null, "a profile without chants makes no caster");
            check(h, hb.devotion(skel) == 60, "the profile's devotion, got " + hb.devotion(skel));
            var stack = new ItemStack(hb);
            check(h, hb.setAwakened(stack, skel, true), "a follower mob awakens a charged blade");
            check(h, Math.abs(HexbladeItem.awakenedDamage(stack) - (2 + 6)) < EPS && Math.abs(HexbladeItem.elementalPower(stack) - 6) < EPS, "devotion 60 feeds awakenedDamage (2 + 60/10) and elemental power (60/10), got " + HexbladeItem.awakenedDamage(stack) + " / " + HexbladeItem.elementalPower(stack));

            var root = skel.getPersistentData().getCompound(EidolonUnchained.MOD_ID);
            var caster = root.getCompound("caster");
            caster.putDouble("devotion", 25);                                // the entity NBT beats the profile
            root.put("caster", caster);
            skel.getPersistentData().put(EidolonUnchained.MOD_ID, root);
            check(h, hb.devotion(skel) == 25, "entity NBT caster.devotion overrides the profile, got " + hb.devotion(skel));

            EntityUtil.enthrall(p, skel);                                    // a thrall keeps its own devotion, not the owner's
            var reputation = h.getLevel().getServer().overworld().getCapability(IReputation.INSTANCE).resolve().orElseThrow();
            reputation.setReputation(p.getUUID(), APOSTLE, 40);              // straight on the capability: Patrons.setReputation stops at the acolyte stage (10)
            check(h, hb.devotion(skel) == 25, "a thrall is not linked to its owner's reputation (40): its own devotion (25), got " + hb.devotion(skel));
            com.bluelotuscoding.eidolonunchained.patron.Patrons.setMobReputation(skel, APOSTLE, 37);
            check(h, hb.devotion(skel) == 37, "the mob's own reputation, when above its profile devotion, got " + hb.devotion(skel));
            com.bluelotuscoding.eidolonunchained.patron.Patrons.setMobReputation(skel, APOSTLE, 0);
            check(h, hb.devotion(skel) == 25 && !com.bluelotuscoding.eidolonunchained.patron.Patrons.hasMobReputation(skel), "0 clears it: back to the profile's 25, got " + hb.devotion(skel));

            var plain = mob(h, EntityType.ZOMBIE, 1, 6);                     // a profile through an equipped grant counts as well
            var grant = new ItemStack(Items.IRON_SWORD);
            CasterProfileResolver.writeGrant(grant, BLADE_WIELDER, List.of(), null);
            plain.setItemSlot(EquipmentSlot.OFFHAND, grant);
            check(h, hb.devotion(plain) == 60, "a grant's profile reference gives the devotion, got " + hb.devotion(plain));

            EUGameTests.told(p);                                             // the blade speaks to the players near a mob wielder
            hb.setAwakened(new ItemStack(hb), skel, false);
            check(h, EUGameTests.told(p).isEmpty(), "sleeping says nothing");
            check(h, hb.setAwakened(new ItemStack(hb), skel, true), "awakens again");
            check(h, EUGameTests.told(p).stream().anyMatch(hb.settings().dialogue::contains), "a mob's blade speaks to the player within 16 blocks");
            check(h, hb.devotion(p) == 40 && EUGameTests.reputation(p, APOSTLE) == 40, "a player's own devotion is still their reputation, got " + hb.devotion(p));
            h.succeed();
        } finally {
            EUGameTests.leave(p);
        }
    }

    /** MobCasting.tickHexblade by hand: recharge, awaken with a target at full charge, drain, spend, sleep, follower rules, whileHeld. */
    private static void hexbladeMobTick(GameTestHelper h) {
        var hb = blade(h);
        var s = hb.settings();
        var skel = mob(h, EntityType.WITHER_SKELETON, 6, 6);
        var zombie = mob(h, EntityType.ZOMBIE, 1, 6);
        var g = golem(h, 3, 6);
        skel.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(hb));
        var held = skel.getMainHandItem();
        check(h, held.getItem() == hb, "the blade is in the mob's hand");

        held.setDamageValue(100);
        MobCasting.tickHexblade(skel);
        check(h, !HexbladeItem.isAwakened(held) && held.getDamageValue() == 100 - s.rechargePerTick, "no target: dormant and recharging, damage " + held.getDamageValue());
        skel.setTarget(g);
        MobCasting.tickHexblade(skel);
        check(h, !HexbladeItem.isAwakened(held) && held.getDamageValue() == 100 - 2 * s.rechargePerTick, "a target but not fully charged: stays dormant, recharges, damage " + held.getDamageValue());

        held.setDamageValue(0);
        MobCasting.tickHexblade(skel);
        check(h, HexbladeItem.isAwakened(held) && held.getDamageValue() == s.drainPerTick, "a target at full charge: awakens and drains " + s.drainPerTick + ", damage " + held.getDamageValue());
        check(h, Math.abs(HexbladeItem.awakenedDamage(held) - 2) < EPS && HexbladeItem.elementalPower(held) == 0f, "devotion 0 (no profile): awakenedDamage 2, elemental 0");
        MobCasting.tickHexblade(skel);
        check(h, HexbladeItem.isAwakened(held) && held.getDamageValue() == 2 * s.drainPerTick, "it keeps draining while awake, damage " + held.getDamageValue());

        skel.removeAllEffects();                                             // .whileHeld (hexblade.js): awakened, age % 40 == 0 gives Speed I
        skel.tickCount = 40;
        MobCasting.tickHexblade(skel);
        check(h, skel.hasEffect(MobEffects.MOVEMENT_SPEED), ".whileHeld runs for a mob wielder");
        skel.removeAllEffects();
        skel.tickCount = 41;
        MobCasting.tickHexblade(skel);
        check(h, !skel.hasEffect(MobEffects.MOVEMENT_SPEED), "age 41: the script does nothing");

        int spent = hb.getMaxDamage(held) - (s.rechargePerTick + 1);         // spent: sleeps, and cannot awaken again until recharged
        held.setDamageValue(spent);
        MobCasting.tickHexblade(skel);
        check(h, !HexbladeItem.isAwakened(held) && held.getDamageValue() == spent, "spent: the blade sleeps");
        MobCasting.tickHexblade(skel);
        check(h, !HexbladeItem.isAwakened(held) && held.getDamageValue() == spent - s.rechargePerTick, "an uncharged blade does not re-awaken, it recharges");

        held.setDamageValue(0);
        MobCasting.tickHexblade(skel);
        check(h, HexbladeItem.isAwakened(held), "charged again: awake");
        skel.setTarget(null);
        MobCasting.tickHexblade(skel);
        check(h, !HexbladeItem.isAwakened(held) && HexbladeItem.awakenedDamage(held) == 0 && held.getDamageValue() == 0, "no target: the blade sleeps, its powers are cleared and it recharges, damage " + held.getDamageValue());

        zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(hb));       // a zombie does not follow the Apostle: the blade stays dormant
        var zheld = zombie.getMainHandItem();
        zombie.setTarget(g);
        MobCasting.tickHexblade(zombie);
        check(h, !Patrons.isFollower(zombie, APOSTLE) && !HexbladeItem.isAwakened(zheld), "a non-follower never awakens the blade");
        Patrons.setMobPatron(zombie, APOSTLE);                               // /eu patron set: now it does
        MobCasting.tickHexblade(zombie);
        check(h, HexbladeItem.isAwakened(zheld), "a mob given the Apostle as patron awakens it");
        Patrons.setMobPatron(zombie, null);                                  // patron revoked: asleep on the next tick (D47.7)
        MobCasting.tickHexblade(zombie);
        check(h, !HexbladeItem.isAwakened(zheld), "patron removed: the next tick puts the blade to sleep");

        var iron = mob(h, EntityType.WITHER_SKELETON, 5, 5);                 // a mob holding anything else is left alone
        iron.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        iron.setTarget(g);
        MobCasting.tickHexblade(iron);
        check(h, iron.getMainHandItem().getItem() == Items.IRON_SWORD && !HexbladeItem.isAwakened(iron.getMainHandItem()) && !iron.getMainHandItem().getOrCreateTag().contains(EidolonUnchained.MOD_ID), "no hexblade: nothing happens, got " + iron.getMainHandItem().getTag());

        // a draining blade's new Damage is wear, not new gear (no caster refresh, no 'equip' event); awakening is a change
        var worn = held.copy();
        worn.setDamageValue(held.getDamageValue() + 7);
        check(h, com.bluelotuscoding.eidolonunchained.world.WorldEvents.onlyWear(held, worn), "a Damage-only change is wear");
        var woke = held.copy();
        hb.setAwakened(woke, skel, !HexbladeItem.isAwakened(woke));
        check(h, !com.bluelotuscoding.eidolonunchained.world.WorldEvents.onlyWear(held, woke) && !com.bluelotuscoding.eidolonunchained.world.WorldEvents.onlyWear(held, new ItemStack(Items.IRON_SWORD)), "awakening, or another item, is a real change");

        // a shield-blocked hit reaches LivingHurtEvent at 0: no .onHit, the blade gains no energy
        held.setDamageValue(50);
        var mobHit = h.getLevel().damageSources().mobAttack(skel);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingHurtEvent(g, mobHit, 0));
        check(h, held.getDamageValue() == 50, "a blocked (0) hit feeds nothing, damage " + held.getDamageValue());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingHurtEvent(g, mobHit, 3));
        check(h, held.getDamageValue() == Math.max(50 - s.hitEnergy, 0), "a landed hit feeds the blade, damage " + held.getDamageValue());
        h.succeed();
    }

    /** The same through Minecraft's own ticking: the awakened mob's hit is the god's necrotic damage, exactly like a player's. */
    private static void hexbladeMobRealTicks(GameTestHelper h) {
        var hb = blade(h);
        var skel = mob(h, EntityType.WITHER_SKELETON, 6, 6);
        var g = golem(h, 3, 6);
        clear(h, g, skel);
        skel.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(hb));
        var held = skel.getMainHandItem();
        skel.setTarget(g);
        h.runAfterDelay(5, () -> {
            check(h, HexbladeItem.isAwakened(held) && held.getDamageValue() > 0, "ticking on its own, the mob with a target awakened the blade and drained it, damage " + held.getDamageValue());
            float full = g.getHealth();
            g.hurt(skel.damageSources().mobAttack(skel), 6f);
            check(h, g.getHealth() == full, "the awakened mob's physical hit is replaced");
            h.runAfterDelay(3, () -> {
                check(h, Math.abs(full - g.getHealth() - 6 * magicPower(skel)) < EPS, "the whole hit came back as necrotic, lost " + (full - g.getHealth()));
                check(h, g.getLastDamageSource() != null && g.getLastDamageSource().is(key(NECROTIC)) && g.getLastDamageSource().getEntity() == skel, "necrotic, caused by the skeleton");
                skel.setTarget(null);
                h.runAfterDelay(3, () -> {
                    check(h, !HexbladeItem.isAwakened(held), "the target is gone: the blade went back to sleep on its own");
                    h.succeed();
                });
            });
        });
    }

    private static final String HITS = "eu_hexblade_hits";   // testpack hexblade_hits.js: its .onHit counts calls on the target

    /** A script's entity.persistentData: KubeJS keeps it in its own field on the entity, not in Forge's tag. */
    private static net.minecraft.nbt.CompoundTag scriptData(LivingEntity e) {
        return ((dev.latvian.mods.kubejs.core.EntityKJS) e).kjs$getPersistentData();
    }

    private static int hits(LivingEntity target) {
        return scriptData(target).getInt(HITS);
    }

    /**
     * A mob's melee hit fires the blade's .onHit exactly once (awakened or not), the awakened divine follow-up hit does not
     * fire it again, and the target keeps its normal invulnerability frames (the no-iframes perk is for players, who also fire
     * .onHit exactly once through hurtEnemy).
     */
    private static void hexbladeMobOnHitOnce(GameTestHelper h) {
        var cb = (HexbladeItem) item(h, EUGameTests.rl("eu_examples:counting_blade"));
        var p = EUGameTests.player(h);
        boolean handedOff = false;
        try {
            p.setGameMode(GameType.SURVIVAL);
            var awake = new ItemStack(cb);
            var skel = mob(h, EntityType.WITHER_SKELETON, 6, 6);
            check(h, cb.setAwakened(awake, skel, true), "the follower mob awakened the blade");
            skel.setItemSlot(EquipmentSlot.MAINHAND, awake);
            var skel2 = mob(h, EntityType.WITHER_SKELETON, 7, 6);
            skel2.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(cb));
            var g = golem(h, 2, 6);
            var g2 = golem(h, 4, 6);
            var g3 = golem(h, 2, 3);
            clear(h, g, g2, g3);

            g.hurt(skel.damageSources().mobAttack(skel), 6f);
            check(h, hits(g) == 1 && scriptData(g).getBoolean("eu_hexblade_awakened"), "awakened mob hit: .onHit fired once, awakened=true, hits " + hits(g));

            float full2 = g2.getHealth();
            g2.hurt(skel2.damageSources().mobAttack(skel2), 6f);
            check(h, hits(g2) == 1 && !scriptData(g2).getBoolean("eu_hexblade_awakened"), "dormant mob hit: .onHit fired once, awakened=false, hits " + hits(g2));
            check(h, Math.abs(full2 - g2.getHealth() - 6) < EPS, "the dormant hit stays physical, lost " + (full2 - g2.getHealth()));
            check(h, g2.invulnerableTime > 10, "the mob's hit left the target's invulnerability frames alone, got " + g2.invulnerableTime);
            g2.hurt(skel2.damageSources().mobAttack(skel2), 6f);
            check(h, hits(g2) == 1, "a second hit inside the frames is not a hit: still one .onHit, got " + hits(g2));

            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(cb));
            swing(p, g3);
            check(h, hits(g3) == 1, "a player's swing fires .onHit exactly once, got " + hits(g3));
            check(h, g3.invulnerableTime == 0, "...and still drops the target's invulnerability frames (players keep that perk), got " + g3.invulnerableTime);

            h.runAfterDelay(3, () -> {
                try {
                    check(h, hits(g) == 1, "the queued divine follow-up hit did not fire .onHit again, hits " + hits(g));
                    check(h, g.getHealth() < g.getMaxHealth() && g.getLastDamageSource().is(key(NECROTIC)), "...but it landed, necrotic");
                    h.succeed();
                } finally {
                    EUGameTests.leave(p);
                }
            });
            handedOff = true;
        } finally {
            if (!handedOff) EUGameTests.leave(p);
        }
    }

    /**
     * Play-check note (Bone Blade): "the swing hit the practice zombie: gone". A real player swing (Player.attack) with an
     * awakened blade: the zombie is damaged, not discarded; a strong enough divine hit kills it (necrotic, death
     * animation, then it is removed like any dead mob).
     */
    private static void hexbladePlayerSwingZombie(GameTestHelper h) {
        var hb = blade(h);
        var p = EUGameTests.player(h);
        try {
            p.setGameMode(GameType.SURVIVAL);
            follow(h, p, 10);
            var zombie = mob(h, EntityType.ZOMBIE, 4, 5);
            zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));   // no sunburn in the test world
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(hb));
            var held = p.getMainHandItem();
            check(h, hb.setAwakened(held, p, true), "awakened");
            var mods = hb.getAttributeModifiers(EquipmentSlot.MAINHAND, held);
            p.getAttributes().addTransientAttributeModifiers(mods);          // a test player never ticks: apply the weapon's attributes as the hand would
            float full = zombie.getMaxHealth();
            swing(p, zombie);
            check(h, zombie.getHealth() == full && zombie.isAlive() && !zombie.isRemoved(), "the physical part of the swing is replaced, the zombie is untouched this tick");
            h.runAfterDelay(3, () -> {
                float lost = full - zombie.getHealth();
                check(h, zombie.isAlive() && !zombie.isRemoved() && !zombie.isDeadOrDying(), "rep 10: the zombie survives the swing (health " + zombie.getHealth() + ")");
                check(h, lost > 5 && lost < full, "...damaged, lost " + lost + " of " + full);
                check(h, zombie.getLastDamageSource() != null && zombie.getLastDamageSource().is(key(NECROTIC)) && zombie.getLastDamageSource().getEntity() == p, "by necrotic damage from the player");
                p.getAttributes().removeAttributeModifiers(mods);
                h.getLevel().getServer().overworld().getCapability(IReputation.INSTANCE).ifPresent(r -> r.setReputation(p.getUUID(), APOSTLE, 100));   // a devoted follower (Patrons.setReputation stops at the acolyte stage): the blade outweighs a zombie
                hb.setAwakened(held, p, false);
                check(h, hb.setAwakened(held, p, true), "awakened again at reputation 100");
                p.getAttributes().addTransientAttributeModifiers(hb.getAttributeModifiers(EquipmentSlot.MAINHAND, held));
                zombie.setHealth(full);
                zombie.invulnerableTime = 0;
                swing(p, zombie);
                h.runAfterDelay(3, () -> {
                    check(h, zombie.isDeadOrDying() && zombie.getHealth() <= 0, "rep 100: the divine swing kills the zombie, health " + zombie.getHealth());
                    check(h, !zombie.isRemoved(), "it is dying (death animation), not discarded");
                    check(h, zombie.getLastDamageSource() != null && zombie.getLastDamageSource().is(key(NECROTIC)), "killed by necrotic damage");
                    h.runAfterDelay(25, () -> {
                        check(h, zombie.isRemoved(), "after the death animation it is gone like any dead mob: that is the 'gone' of the play check, a kill");
                        h.succeed();
                        EUGameTests.leave(p);
                    });
                });
            });
        } catch (RuntimeException e) {
            EUGameTests.leave(p);
            throw e;
        }
    }

    /** A full-strength swing: the test player never ticks, so its attack-strength counter is filled by hand. */
    private static void swing(ServerPlayer p, LivingEntity target) {
        try {
            var f = LivingEntity.class.getDeclaredField("attackStrengthTicker");   // dev (Mojang) name: tests run in dev only
            f.setAccessible(true);
            f.setInt(p, 100);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        p.attack(target);
    }

    private static double speed(HexbladeItem hb, ItemStack stack) {
        double sum = 0;
        for (var m : hb.getAttributeModifiers(EquipmentSlot.MAINHAND, stack).get(Attributes.ATTACK_SPEED)) sum += m.getAmount();
        return sum;
    }

    // ---- helpers ----

    /** Pledges the player to the Apostle and sets the reputation. */
    private static void follow(GameTestHelper h, ServerPlayer p, double reputation) {
        var refused = Patrons.pledge(p, APOSTLE);
        check(h, refused == null, "pledged to the Apostle" + (refused == null ? "" : ": " + refused.getString()));
        Patrons.setReputation(p, APOSTLE, reputation);
    }

    /** deity.js: .devotion([[0, 1.0], [25, 1.15], [100, 2.0]]), linear between the points, flat beyond. */
    private static double apostleDevotion(double rep) {
        if (rep <= 0) return 1.0;
        if (rep <= 25) return 1.0 + 0.15 * rep / 25;
        if (rep <= 100) return 1.15 + 0.85 * (rep - 25) / 75;
        return 2.0;
    }

    /** Eidolon multiplies magic damage by the attacker's magic power after EU's pipeline (1 unless gear changes it). */
    private static double magicPower(LivingEntity attacker) {
        var inst = attacker.getAttribute(EidolonAttributes.MAGIC_POWER.get());
        return inst == null ? 1 : inst.getValue();
    }

    /** What Eidolon's worktable shows (WorktableContainer.updateCraftingResult): scroll in the 3x3, shards in the reagent slots first. */
    private static ItemStack worktable(GameTestHelper h, ItemStack centre, ItemStack scroll, int shards) {
        var core = new SimpleContainer(9);
        var extras = new SimpleContainer(4);
        core.setItem(4, centre.copy());
        core.setItem(0, scroll.copy());
        int[] coreFree = {1, 2, 3, 5, 6, 7, 8};
        for (int i = 0; i < shards; i++) {
            var shard = new ItemStack(Registry.SOUL_SHARD.get());
            if (i < 4) extras.setItem(i, shard);
            else core.setItem(coreFree[i - 4], shard);
        }
        if (extras.isEmpty()) return ItemStack.EMPTY;       // the worktable asks its recipes only when a reagent slot is filled
        for (WorktableRecipe r : h.getLevel().getRecipeManager().getAllRecipesFor(EidolonRecipes.WORKTABLE_TYPE.get()))
            if (r.matches(core, extras)) return r.getResult();
        return ItemStack.EMPTY;
    }

    private static ItemStack scroll(GameTestHelper h, ResourceLocation chant) {
        var s = ImbueRecipe.scrollFor(chant);
        check(h, !s.isEmpty(), "a written scroll of " + chant + " (its chant recipe is loaded)");
        return s;
    }

    private static ItemStack protectionPiece(net.minecraft.world.item.Item item, int level) {
        var s = new ItemStack(item);
        s.enchant(EUEnchantments.DEITYS_PROTECTION.get(), level);
        return s;
    }

    /** A Deity's Protection piece with grave_curse bound (what the worktable makes). */
    private static ItemStack bound(net.minecraft.world.item.Item item, int level) {
        var s = protectionPiece(item, level);
        ImbueNbt.setProtection(s, GRAVE_CURSE, APOSTLE);
        return s;
    }

    private static ISoul fillMana(GameTestHelper h, LivingEntity e) {
        var soul = e.getCapability(ISoul.INSTANCE).resolve().orElse(null);
        check(h, soul != null, "every mob has a mana pool (D45.7)");
        soul.setMaxMagic(100);
        soul.setMagic(100);
        return soul;
    }

    private static int spellCost(GameTestHelper h, ResourceLocation chant) {
        var spell = elucent.eidolon.registries.Spells.find(chant);
        check(h, spell != null, "chant " + chant + " is registered");
        return spell.getCost();
    }

    private static double share(int level) {
        var shares = EUConfig.PROTECTION_MANA_SHARE.get();
        return shares.isEmpty() ? 1.0 : shares.get(Math.min(level, shares.size()) - 1);
    }

    private static int cooldown(int level) {
        var cools = EUConfig.PROTECTION_COOLDOWN_TICKS.get();
        return cools.isEmpty() ? 100 : cools.get(Math.min(level, cools.size()) - 1);
    }

    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, int x, int z) {
        var m = h.spawn(type, new BlockPos(x, 1, z));
        m.setNoAi(true);
        return m;
    }

    /** A NoAI iron golem with 1000 health: no armour, nothing reduces magic. */
    private static Mob golem(GameTestHelper h, int x, int z) {
        var g = mob(h, EntityType.IRON_GOLEM, x, z);
        g.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        g.setHealth(1000);
        return g;
    }

    private static HexbladeItem blade(GameTestHelper h) {
        var item = item(h, BONE_BLADE);
        check(h, item instanceof HexbladeItem, "the Bone Blade is a scripted hexblade");
        return (HexbladeItem) item;
    }

    private static net.minecraft.world.item.Item item(GameTestHelper h, ResourceLocation id) {
        check(h, ForgeRegistries.ITEMS.containsKey(id), id + " is registered");
        return ForgeRegistries.ITEMS.getValue(id);
    }

    private static double attack(HexbladeItem hb, ItemStack stack) {
        double sum = 0;
        for (var m : hb.getAttributeModifiers(EquipmentSlot.MAINHAND, stack).get(Attributes.ATTACK_DAMAGE)) sum += m.getAmount();
        return sum;
    }

    private static Attribute attr(GameTestHelper h, String id) {
        var a = ForgeRegistries.ATTRIBUTES.getValue(EUGameTests.rl(id));
        check(h, a != null && ForgeRegistries.ATTRIBUTES.containsKey(EUGameTests.rl(id)), "attribute " + id + " is registered");
        return a;
    }

    private static net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> key(ResourceLocation id) {
        return net.minecraft.resources.ResourceKey.create(Registries.DAMAGE_TYPE, id);
    }

    private static void mod(GameTestHelper h, LivingEntity e, String id, double amount, AttributeModifier.Operation op) {
        e.getAttribute(attr(h, id)).addTransientModifier(new AttributeModifier(UUID.randomUUID(), "eu-test", amount, op));
    }

    /** Removes every divine modifier and base value from the entities. */
    private static void clear(GameTestHelper h, LivingEntity... entities) {
        for (var e : entities)
            for (var id : DIVINE_ATTRS) {
                var inst = e.getAttribute(attr(h, id));
                if (inst == null) continue;
                inst.removeModifiers();
                inst.setBaseValue(0);
            }
    }

    /** Health the target loses from one hit (full health first, hurt cooldown cleared). */
    private static void expect(GameTestHelper h, LivingEntity target, DamageSource src, float amount, double want, String what) {
        target.setHealth(target.getMaxHealth());
        target.invulnerableTime = 0;
        float before = target.getHealth();
        target.hurt(src, amount);
        float got = before - target.getHealth();
        check(h, Math.abs(got - want) < EPS, what + ": expected " + want + ", dealt " + got);
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        EUGameTests.check(h, ok, what);
    }
}
