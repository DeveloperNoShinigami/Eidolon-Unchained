package com.bluelotuscoding.eidolonunchained.api;

import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeItem;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * {@code EidolonUnchained.hexblade(stack)}: reads a scripted hexblade ({@link HexbladeItem}) or, when Hexblades Renewed
 * is loaded, one of its blades (through the NBT keys its {@code IHexblade} writes: {@code awakened},
 * {@code hexElementalDamage}, {@code hexSwordDamage}); Hexblades' blades are all bound to {@code hexblades:blade}.
 */
public final class HexbladeHelper {
    public static final ResourceLocation HEXBLADES_DEITY = new ResourceLocation("hexblades", "blade");
    private final ItemStack stack;

    HexbladeHelper(ItemStack stack) {
        this.stack = stack == null ? ItemStack.EMPTY : stack;
    }

    public static boolean hexbladesLoaded() {
        return ModList.get().isLoaded("hexblades");
    }

    private static Class<?> hexbladeClass;
    private static boolean hexbladeClassLooked;

    /** Hexblades is a runtime-only dependency, so its {@code IHexblade} interface is found by name once. */
    private static @Nullable Class<?> hexbladeClass() {
        if (!hexbladeClassLooked) {
            hexbladeClassLooked = true;
            try {
                hexbladeClass = Class.forName("alexthw.hexblades.common.items.IHexblade");
            } catch (ClassNotFoundException e) {
                hexbladeClass = null;
            }
        }
        return hexbladeClass;
    }

    private boolean isMod() {
        if (stack.isEmpty() || !hexbladesLoaded()) return false;
        var c = hexbladeClass();
        return c != null && c.isInstance(stack.getItem());
    }

    @Info("A scripted hexblade or a Hexblades Renewed blade")
    public boolean isHexblade() {
        return stack.getItem() instanceof HexbladeItem || isMod();
    }

    public boolean isScripted() {
        return stack.getItem() instanceof HexbladeItem;
    }

    public boolean isAwakened() {
        if (stack.getItem() instanceof HexbladeItem) return HexbladeItem.isAwakened(stack);
        return isMod() && stack.hasTag() && stack.getTag().getBoolean("awakened");
    }

    public double elementalPower() {
        if (stack.getItem() instanceof HexbladeItem) return HexbladeItem.elementalPower(stack);
        return isMod() && stack.hasTag() ? stack.getTag().getFloat("hexElementalDamage") : 0;
    }

    public double awakenedDamage() {
        if (stack.getItem() instanceof HexbladeItem) return HexbladeItem.awakenedDamage(stack);
        return isMod() && stack.hasTag() ? stack.getTag().getDouble("hexSwordDamage") : 0;
    }

    @Info("The bound deity id (Hexblades Renewed blades: 'hexblades:blade'), or null")
    public @Nullable String deity() {
        if (stack.getItem() instanceof HexbladeItem h) return h.deity() == null ? null : h.deity().toString();
        return isMod() ? HEXBLADES_DEITY.toString() : null;
    }

    @Info("Awaken or sleep a scripted hexblade (server); false when it is not one or not charged")
    public boolean setAwakened(LivingEntity wielder, boolean awakened) {
        if (!(stack.getItem() instanceof HexbladeItem h) || wielder.level().isClientSide()) return false;
        return h.setAwakened(stack, wielder, awakened);
    }

    @Info("Make the blade say one of its lines (to a mob wielder's nearby players)")
    public void talk(LivingEntity wielder) {
        if (stack.getItem() instanceof HexbladeItem h) h.talk(wielder);
    }
}
