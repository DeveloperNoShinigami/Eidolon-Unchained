package com.bluelotuscoding.eidolonunchained.thrall;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;

/**
 * The gear rules for humanoid thralls (the tag {@code eidolonunchained:humanoid_thralls}, an editable data tag). The owner
 * hands gear over in the thrall screen ({@link ThrallMenu}), whose equipment slots follow these rules:
 * <ul>
 *   <li>armour only in its own slot, a shield in the off hand, a weapon or tool in the main hand; anything else is refused;</li>
 *   <li>gear given this way always drops when the thrall dies (vanilla drop chance above 1: it also drops without a player
 *   kill and keeps its durability); vanilla saves the chances with the mob, so this survives a reload. Gear taken back
 *   returns to vanilla's chance.</li>
 * </ul>
 */
public final class ThrallGear {
    public static final TagKey<EntityType<?>> HUMANOID_THRALLS = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(EidolonUnchained.MOD_ID, "humanoid_thralls"));
    /** Above 1 vanilla always drops the piece, intact. */
    private static final float ALWAYS_DROPS = 2.0F;
    /** Vanilla's chance for gear a mob spawned with. */
    private static final float VANILLA_DROP = 0.085F;

    private ThrallGear() {
    }

    /** The slot this item is worn or held in by a thrall, or null when it is not gear (food, blocks, ...). */
    public static EquipmentSlot slotFor(ItemStack stack) {
        var slot = Mob.getEquipmentSlotForItem(stack);
        if (slot != EquipmentSlot.MAINHAND) return slot;           // armour, or the shield (off hand)
        var item = stack.getItem();
        boolean weapon = item instanceof TieredItem || item instanceof ProjectileWeaponItem || item instanceof TridentItem
                || stack.getAttributeModifiers(EquipmentSlot.MAINHAND).containsKey(Attributes.ATTACK_DAMAGE);
        return weapon ? slot : null;
    }

    /** Puts the piece (or nothing) in the slot and sets its drop chance: given gear always drops, an empty slot goes back to vanilla's chance. */
    public static void set(Mob mob, EquipmentSlot slot, ItemStack stack) {
        mob.setItemSlot(slot, stack);
        mob.setDropChance(slot, stack.isEmpty() ? VANILLA_DROP : ALWAYS_DROPS);
    }
}
