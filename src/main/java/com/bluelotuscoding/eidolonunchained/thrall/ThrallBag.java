package com.bluelotuscoding.eidolonunchained.thrall;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** A thrall's 9-slot storage bag, saved with the mob in its persistent data ({@code eidolonunchained:{thrall_bag:{Items:[...]}}}). */
public final class ThrallBag {
    public static final int SIZE = 9;
    private static final String KEY = "thrall_bag";

    private ThrallBag() {
    }

    /** A live view of the mob's bag: every change is written back to the mob. */
    public static SimpleContainer open(LivingEntity mob) {
        var items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(mob.getPersistentData().getCompound(EidolonUnchained.MOD_ID).getCompound(KEY), items);
        var bag = new SimpleContainer(items.toArray(new ItemStack[0]));
        bag.addListener(c -> save(mob, c));
        return bag;
    }

    private static void save(LivingEntity mob, Container bag) {
        var items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        for (int i = 0; i < SIZE; i++) items.set(i, bag.getItem(i));
        var root = mob.getPersistentData().getCompound(EidolonUnchained.MOD_ID);
        root.putInt("v", 1);
        root.put(KEY, ContainerHelper.saveAllItems(new net.minecraft.nbt.CompoundTag(), items, false));
        mob.getPersistentData().put(EidolonUnchained.MOD_ID, root);
    }

    /** What the bag holds now, as copies. */
    public static List<ItemStack> contents(LivingEntity mob) {
        var out = new ArrayList<ItemStack>();
        var bag = open(mob);
        for (int i = 0; i < SIZE; i++) if (!bag.getItem(i).isEmpty()) out.add(bag.getItem(i).copy());
        return out;
    }

    /** Empties the bag and returns what was in it (for the thrall's death drops). */
    public static List<ItemStack> takeAll(LivingEntity mob) {
        var out = contents(mob);
        var root = mob.getPersistentData().getCompound(EidolonUnchained.MOD_ID);
        if (root.contains(KEY)) {
            root.remove(KEY);
            mob.getPersistentData().put(EidolonUnchained.MOD_ID, root);
        }
        return out;
    }
}
