package com.bluelotuscoding.eidolonunchained.thrall;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import elucent.eidolon.util.EntityUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Gear for humanoid thralls (the tag {@code eidolonunchained:humanoid_thralls}, an editable data tag), owner only.
 * <ul>
 *   <li><b>Right-click holding gear:</b> a shield goes to the off hand, a weapon or tool to the main hand, armour to its
 *   slot. What was there comes back to the player.</li>
 *   <li><b>Sneak + right-click, empty hand:</b> takes the gear back one piece per click: armour (head to feet), then
 *   the shield, then the main hand.</li>
 *   <li>Gear given this way always drops when the thrall dies (vanilla drop chance above 1: it also drops without a player
 *   kill and keeps its durability); vanilla saves the chances with the mob, so this survives a reload.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class ThrallGear {
    public static final TagKey<EntityType<?>> HUMANOID_THRALLS = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(EidolonUnchained.MOD_ID, "humanoid_thralls"));
    /** Above 1 vanilla always drops the piece, intact. */
    private static final float ALWAYS_DROPS = 2.0F;
    /** Vanilla's chance for gear a mob spawned with. */
    private static final float VANILLA_DROP = 0.085F;
    private static final EquipmentSlot[] TAKE_ORDER = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND, EquipmentSlot.MAINHAND};

    private ThrallGear() {
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getTarget() instanceof Mob mob) || !mob.getType().is(HUMANOID_THRALLS) || !EntityUtil.isEnthralledBy(mob, player)) return;
        var held = player.getMainHandItem();
        if (held.isEmpty() ? !player.isShiftKeyDown() || !take(player, mob) : !give(player, mob, held)) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    /** The slot this item is worn or held in by a thrall, or null when it is not gear (food, blocks, ...). */
    static EquipmentSlot slotFor(ItemStack stack) {
        var slot = Mob.getEquipmentSlotForItem(stack);
        if (slot != EquipmentSlot.MAINHAND) return slot;           // armour, or the shield (off hand)
        var item = stack.getItem();
        boolean weapon = item instanceof TieredItem || item instanceof ProjectileWeaponItem || item instanceof TridentItem
                || stack.getAttributeModifiers(EquipmentSlot.MAINHAND).containsKey(Attributes.ATTACK_DAMAGE);
        return weapon ? slot : null;
    }

    private static boolean give(ServerPlayer player, Mob mob, ItemStack held) {
        var slot = slotFor(held);
        if (slot == null) return false;
        var old = mob.getItemBySlot(slot);
        var given = held.copyWithCount(1);
        if (!player.getAbilities().instabuild) held.shrink(1);
        mob.setItemSlot(slot, given);
        mob.setDropChance(slot, ALWAYS_DROPS);
        if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(old);
        mob.level().playSound(null, mob, SoundEvents.ARMOR_EQUIP_GENERIC, SoundSource.NEUTRAL, 0.8F, 1.0F);
        return true;
    }

    private static boolean take(ServerPlayer player, Mob mob) {
        for (var slot : TAKE_ORDER) {
            var worn = mob.getItemBySlot(slot);
            if (worn.isEmpty()) continue;
            mob.setItemSlot(slot, ItemStack.EMPTY);
            mob.setDropChance(slot, VANILLA_DROP);
            player.getInventory().placeItemBackInInventory(worn);
            mob.level().playSound(null, mob, SoundEvents.ARMOR_EQUIP_GENERIC, SoundSource.NEUTRAL, 0.8F, 1.2F);
            return true;
        }
        return false;
    }
}
