package com.bluelotuscoding.eidolonunchained.hexblade;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.casting.CasterProfileResolver;
import com.bluelotuscoding.eidolonunchained.casting.MobCasting;
import elucent.eidolon.util.EntityUtil;
import net.minecraft.world.entity.Mob;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import elucent.eidolon.capability.IReputation;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Consumer;

import java.util.List;

/**
 * A scripted hexblade: Hexblades Renewed's weapon system (awaken on right-click, devotion-scaled power, durability as
 * the energy pool that drains while awakened and recharges while dormant, no invulnerability frames, on-hit effects,
 * dialogue) bound to <em>any</em> Eidolon deity instead of only Hexblades' own. Made by KubeJS:
 * {@code StartupEvents.registry('item', e => e.create('mypack:bone_blade', 'eidolonunchained:hexblade').deity(...)…)}.
 * State lives in {@code eidolonunchained:{v:1, hexblade:{awakened, damage, speed, elemental}}} (rule C6).
 */
public class HexbladeItem extends SwordItem implements GeoItem {
    public interface DevotionFn {
        double apply(double devotion);
    }

    public interface HitFn {
        void on(ItemStack stack, LivingEntity target, LivingEntity attacker, boolean awakened);
    }

    public interface HeldFn {
        void on(LivingEntity wielder, ItemStack stack, boolean awakened);   // a player, or a mob wielding the blade
    }

    /** Everything the builder decided. */
    public static final class Settings {
        public ResourceLocation deity;
        public @Nullable ResourceLocation geoModel;   // GeckoLib look (HexbladeGeo); null = the flat item model
        public int rechargePerTick = 5;
        public ResourceLocation divineDamage;
        public int drainPerTick = 2;
        public int hitEnergy = 10;
        public double elementalRatio = 10;
        public DevotionFn awakenedDamage = d -> d / 10.0;
        public DevotionFn awakenedSpeed = d -> 0;
        public @Nullable HitFn onHit;
        public @Nullable HeldFn whileHeld;
        public List<String> dialogue = List.of();
        public List<Component> flavor = List.of();
        public List<Component> awakenedTooltip = List.of();
        public @Nullable EnergyColors.Pair energyColor;   // null = the god's (EnergyColors.of)
        public boolean wispBlade;                          // the awakened blade is drawn from wisps instead of the modelled energy bone
        public @Nullable ResourceLocation bladeFx;          // the awakened blade is drawn from this fx effect's locked particles
        public int textColor = 0xFFAA00;
        public boolean noInvulnerabilityFrames = true;
        public boolean talkOnAwaken = true;
    }

    public static final String ROOT = EidolonUnchained.MOD_ID;
    private final Settings s;
    private final double baseAttack;
    private final double baseSpeed;

    public HexbladeItem(Settings settings, Tier tier, int attackBaseline, float speedBaseline, Properties props) {
        super(tier, attackBaseline, speedBaseline, props);
        this.s = settings;
        this.baseAttack = attackBaseline + tier.getAttackDamageBonus();
        this.baseSpeed = speedBaseline;
    }

    // ---- GeckoLib look (only when the builder set geoModel) ----

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        if (s.geoModel != null) controllers.add(HexbladeGeo.controller(this, s.geoModel));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {           // runs in the Item constructor: read settings lazily
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (s.geoModel == null) return IClientItemExtensions.super.getCustomRenderer();
                if (renderer == null) renderer = new com.bluelotuscoding.eidolonunchained.client.HexbladeGeoRenderer(s.geoModel);
                return renderer;
            }
        });
    }

    public Settings settings() {
        return s;
    }

    public @Nullable ResourceLocation deity() {
        return s.deity;
    }

    /** The colour of this blade's energy: its own, else its god's. */
    public EnergyColors.Pair energyColor() {
        return EnergyColors.of(s.deity, s.energyColor);
    }

    /** True: awakened, the blade is Eidolon's wisps filling the model's edge locators and the modelled {@code energy} bone is hidden. */
    public boolean wispBlade() {
        return s.wispBlade || s.bladeFx != null;
    }

    /** The fx effect whose {@code blade} emitters draw the awakened blade (locked particles), or null. */
    public @Nullable ResourceLocation bladeFx() {
        return s.bladeFx;
    }

    /** A dropped awakened blade lights its surroundings too. */
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, net.minecraft.world.entity.item.ItemEntity entity) {
        if (isAwakened(stack) && !entity.level().isClientSide()) HexbladeLight.keep(entity);
        return false;
    }

    // ---- state ----

    private static CompoundTag state(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getCompound(ROOT).getCompound("hexblade") : new CompoundTag();
    }

    private static void write(ItemStack stack, CompoundTag hex) {
        var root = stack.getOrCreateTag().getCompound(ROOT);
        root.putInt("v", 1);
        root.put("hexblade", hex);
        stack.getOrCreateTag().put(ROOT, root);
    }

    public static boolean isAwakened(ItemStack stack) {
        return !stack.isEmpty() && state(stack).getBoolean("awakened");
    }

    public static double awakenedDamage(ItemStack stack) {
        return state(stack).getDouble("damage");
    }

    public static double awakenedSpeed(ItemStack stack) {
        return state(stack).getDouble("speed");
    }

    /** The blade's divine damage: {@code .divineDamage} if set, else the first its god owns; null when the god owns none. */
    public @org.jetbrains.annotations.Nullable ResourceLocation divineDamage() {
        if (s.divineDamage != null) return s.divineDamage;
        for (var d : com.bluelotuscoding.eidolonunchained.damage.DivineDamages.all()) if (s.deity.equals(d.owner)) return d.id;
        return null;
    }

    /** The divine damage an awakened hit becomes as a whole (D56), or null: dormant, or the god owns no divine damage. */
    public @org.jetbrains.annotations.Nullable ResourceLocation awakenedDivineDamage(ItemStack stack) {
        return isAwakened(stack) ? divineDamage() : null;
    }

    /** What awakening adds to the weapon's attack damage; a divine blade's elemental power is part of its (wholly divine) hit. */
    public double awakenedBonus(ItemStack stack) {
        return awakenedDamage(stack) + (divineDamage() != null ? elementalPower(stack) : 0);
    }

    public static float elementalPower(ItemStack stack) {
        return state(stack).getFloat("elemental");
    }

    public int energyLeft(ItemStack stack) {
        return getMaxDamage(stack) - stack.getDamageValue();
    }

    /**
     * The wielder's devotion to the blade's god. Players: their reputation. Mobs, thralls included: their own reputation
     * with the god (a thrall gains a share of its owner's), or the caster profile's {@code .devotion(n)} when that is higher.
     */
    public double devotion(LivingEntity wielder) {
        if (s.deity == null || !(wielder.level() instanceof ServerLevel)) return 0;
        if (wielder instanceof Player) return com.bluelotuscoding.eidolonunchained.patron.Patrons.reputationOf(wielder, s.deity);
        double own = com.bluelotuscoding.eidolonunchained.patron.Patrons.mobReputation(wielder, s.deity);
        return wielder instanceof Mob mob ? Math.max(own, CasterProfileResolver.devotion(mob)) : own;
    }

    /** Awakens (only when fully charged, as Hexblades does) or puts the blade to sleep; recomputes the powers. */
    public boolean setAwakened(ItemStack stack, LivingEntity wielder, boolean awaken) {
        if (awaken && stack.getDamageValue() != 0) return false;
        if (awaken && !com.bluelotuscoding.eidolonunchained.patron.Patrons.isFollower(wielder, s.deity)) {   // D47.7: the blade answers its god's followers only
            if (wielder instanceof ServerPlayer sp) sp.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "eidolonunchained.hexblade.not_follower", com.bluelotuscoding.eidolonunchained.patron.Patrons.deityName(s.deity)), true);
            return false;
        }
        double devotion = devotion(wielder);
        var hex = state(stack);
        hex.putBoolean("awakened", awaken);
        hex.putDouble("damage", awaken ? safe(s.awakenedDamage, devotion) : 0);
        hex.putDouble("speed", awaken ? safe(s.awakenedSpeed, devotion) : 0);
        hex.putFloat("elemental", awaken && s.elementalRatio > 0 ? (float) (devotion / s.elementalRatio) : 0f);
        write(stack, hex);
        if (awaken && s.talkOnAwaken) talk(wielder);
        return true;
    }

    private static double safe(DevotionFn fn, double devotion) {
        try {
            return fn.apply(devotion);
        } catch (RuntimeException e) {
            EidolonUnchained.LOGGER.error("hexblade devotion function threw: {}", e.toString());
            return 0;
        }
    }

    public void toggle(ItemStack stack, LivingEntity wielder) {
        setAwakened(stack, wielder, !isAwakened(stack));
    }

    /** The blade speaks: to a player wielder, or (a mob wielder) to the players within 16 blocks. */
    public void talk(LivingEntity wielder) {
        if (s.dialogue.isEmpty()) return;
        var line = Component.literal(s.dialogue.get(wielder.getRandom().nextInt(s.dialogue.size()))).setStyle(Style.EMPTY.withItalic(true).withColor(TextColor.fromRgb(s.textColor)));
        if (wielder instanceof Player) wielder.sendSystemMessage(line);
        else if (wielder.level() instanceof ServerLevel level)
            for (var p : level.getEntitiesOfClass(ServerPlayer.class, wielder.getBoundingBox().inflate(16))) p.sendSystemMessage(line);
    }

    // ---- behaviour ----

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (s.geoModel != null && level instanceof ServerLevel sl) GeoItem.getOrAssignId(stack, sl);   // each blade animates on its own
        if (level.isClientSide() || !(entity instanceof Player player)) return;
        wielderTick(stack, player, selected || player.getOffhandItem() == stack);
    }

    /**
     * One tick of a held blade: a revoked patron puts it to sleep (D47.7), then {@code whileHeld}, then the energy
     * loop (drain while awakened, recharge while dormant). Players reach it from {@link #inventoryTick}; mobs from
     * {@link MobCasting#tickHexblade}, because Minecraft never ticks a mob's items.
     */
    public void wielderTick(ItemStack stack, LivingEntity wielder, boolean held) {
        boolean awakened = isAwakened(stack);
        if (awakened && !com.bluelotuscoding.eidolonunchained.patron.Patrons.isFollower(wielder, s.deity)) {
            setAwakened(stack, wielder, false);
            awakened = false;
        }
        if (s.whileHeld != null && held) {
            try {
                s.whileHeld.on(wielder, stack, awakened);
            } catch (RuntimeException e) {
                EidolonUnchained.LOGGER.error("hexblade whileHeld threw: {}", e.toString());
            }
        }
        if (awakened && !(wielder instanceof Player p && p.isCreative())) {
            if (energyLeft(stack) > s.rechargePerTick + 1) {
                stack.hurtAndBreak(s.drainPerTick, wielder, w -> w.broadcastBreakEvent(EquipmentSlot.MAINHAND));
            } else {
                setAwakened(stack, wielder, false);                 // spent: the blade sleeps
            }
        } else if (stack.getDamageValue() > 0) {
            stack.setDamageValue(Math.max(stack.getDamageValue() - s.rechargePerTick, 0));
        }
        if (held && isAwakened(stack)) HexbladeLight.keep(wielder);      // the blade and its surroundings are lit while it burns in hand
    }

    /** A mob's blade, each tick: awakens when the mob has a target and the blade is fully charged, sleeps without one. */
    public void mobTick(ItemStack stack, Mob mob) {
        var target = mob.getTarget();
        boolean fighting = target != null && target.isAlive();
        if (fighting && !isAwakened(stack)) setAwakened(stack, mob, true);      // refused unless charged and the mob follows the god
        else if (!fighting && isAwakened(stack)) setAwakened(stack, mob, false);
        wielderTick(stack, mob, true);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (s.noInvulnerabilityFrames && target.invulnerableTime > 0) target.invulnerableTime = 0;
        hit(stack, target, attacker);
        return true;
    }

    /**
     * A mob's melee hit with the blade: Minecraft never calls {@link #hurtEnemy} for a mob, so {@code DivineDamages.onHurt}
     * calls this once per landed hit. Same {@code .onHit} and energy as a player's hit, but the target keeps its normal
     * invulnerability frames (no-iframes is a player-only perk: a mob that ignored them would shred players).
     */
    public void mobHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        hit(stack, target, attacker);
    }

    private void hit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean awakened = isAwakened(stack);
        if (s.onHit != null) {
            try {
                s.onHit.on(stack, target, attacker, awakened);
            } catch (RuntimeException e) {
                EidolonUnchained.LOGGER.error("hexblade onHit threw: {}", e.toString());
            }
        }
        stack.setDamageValue(Math.max(stack.getDamageValue() - s.hitEnergy, 0));   // a hit feeds the blade
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return oldStack.getItem() != newStack.getItem();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        if (slot != EquipmentSlot.MAINHAND) return super.getAttributeModifiers(slot, stack);
        Multimap<Attribute, AttributeModifier> map = HashMultimap.create();
        boolean awakened = isAwakened(stack);
        map.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier", baseAttack + (awakened ? awakenedBonus(stack) : 0), AttributeModifier.Operation.ADDITION));
        map.put(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Weapon modifier", baseSpeed + (awakened ? awakenedSpeed(stack) : 0), AttributeModifier.Operation.ADDITION));
        return map;
    }

    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        for (var line : s.flavor) tooltip.add(line.copy().setStyle(Style.EMPTY.withItalic(true).withColor(TextColor.fromRgb(s.textColor))));
        if (s.deity != null) tooltip.add(Component.translatable("eidolonunchained.hexblade.bound", prettify(s.deity)).withStyle(ChatFormatting.GOLD));
        boolean awakened = isAwakened(stack);
        tooltip.add(Component.translatable(awakened ? "eidolonunchained.hexblade.awakened" : "eidolonunchained.hexblade.dormant").withStyle(awakened ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY));
        if (Screen.hasShiftDown()) {
            tooltip.add(Component.translatable("eidolonunchained.hexblade.awakened_damage", String.format("%.1f", awakenedBonus(stack))).withStyle(ChatFormatting.BLUE));
            tooltip.add(Component.translatable("eidolonunchained.hexblade.energy", energyLeft(stack), getMaxDamage(stack)).withStyle(ChatFormatting.BLUE));
            for (var line : s.awakenedTooltip) tooltip.add(line.copy().withStyle(ChatFormatting.BLUE));
        } else {
            tooltip.add(Component.translatable("eidolonunchained.hexblade.shift").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static String prettify(ResourceLocation id) {
        var p = id.getPath().replace('_', ' ');
        return p.isEmpty() ? id.toString() : Character.toUpperCase(p.charAt(0)) + p.substring(1);
    }
}
