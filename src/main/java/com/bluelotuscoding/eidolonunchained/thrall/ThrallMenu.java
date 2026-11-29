package com.bluelotuscoding.eidolonunchained.thrall;

import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The thrall screen's container (the vanilla horse-inventory pattern): the owner's inventory under the thrall's equipment
 * (humanoid thralls only: 4 armour slots, main hand, off hand, validated by {@link ThrallGear#slotFor}), its 9-slot bag
 * ({@link ThrallBag}), and live stats synced as data slots. What never changes while open (owner, patron, chants) is
 * written once when the screen opens ({@link Info}).
 */
public final class ThrallMenu extends AbstractContainerMenu {
    /** The equipment container's slot order: the four armour pieces head to feet, then main hand, then off hand. */
    public static final EquipmentSlot[] GEAR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
    private static final ResourceLocation[] EMPTY_ICONS = {InventoryMenu.EMPTY_ARMOR_SLOT_HELMET, InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE,
            InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS, InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS, null, InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD};

    // data slot indexes (all shorts on the wire; values are clamped)
    public static final int HEALTH = 0, MAX_HEALTH = 1, ARMOUR = 2, ATTACK = 3, SPEED = 4, ENERGY = 5, MAX_ENERGY = 6, AWAKE = 7, REPUTATION = 8, DATA_COUNT = 9;

    /** What the screen shows that does not change while it is open. */
    public record Info(int entityId, boolean gear, String owner, @Nullable ResourceLocation patron, List<ResourceLocation> chants) {
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entityId);
            buf.writeBoolean(gear);
            buf.writeUtf(owner);
            buf.writeBoolean(patron != null);
            if (patron != null) buf.writeResourceLocation(patron);
            buf.writeCollection(chants, FriendlyByteBuf::writeResourceLocation);
        }

        public static Info read(FriendlyByteBuf buf) {
            return new Info(buf.readVarInt(), buf.readBoolean(), buf.readUtf(), buf.readBoolean() ? buf.readResourceLocation() : null, buf.readList(FriendlyByteBuf::readResourceLocation));
        }
    }

    public final Info info;
    /** The thrall; null on the client. */
    private final @Nullable LivingEntity mob;
    private final ContainerData data;
    /** Slots [0, thrallSlots) belong to the thrall: gear first when it has any, then the bag. */
    private final int gearSlots;
    private final int thrallSlots;

    /** Client side: built from what the server wrote when it opened the screen. */
    public ThrallMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        this(id, inventory, null, Info.read(buf));
    }

    /** Server side: the thrall's own containers, synced to the opening player. */
    public ThrallMenu(int id, Inventory inventory, @Nullable LivingEntity mob, Info info) {
        super(ThrallScreens.MENU.get(), id);
        this.mob = mob;
        this.info = info;
        this.data = mob == null ? new SimpleContainerData(DATA_COUNT) : new Stats(mob);
        addDataSlots(data);
        Container gear = mob instanceof Mob m ? new Equipment(m) : new SimpleContainer(GEAR.length);
        if (info.gear()) {
            for (int i = 0; i < 4; i++) addSlot(new GearSlot(gear, i, 8, 22 + 18 * i));
            addSlot(new GearSlot(gear, 4, 82, 22));
            addSlot(new GearSlot(gear, 5, 82, 40));
        }
        gearSlots = info.gear() ? GEAR.length : 0;
        Container bag = mob == null ? new SimpleContainer(ThrallBag.SIZE) : ThrallBag.open(mob);
        for (int i = 0; i < ThrallBag.SIZE; i++) addSlot(new Slot(bag, i, 104 + 18 * (i % 3), 22 + 18 * (i / 3)));
        thrallSlots = gearSlots + ThrallBag.SIZE;
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new Slot(inventory, 9 + r * 9 + c, 8 + c * 18, 102 + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inventory, c, 8 + c * 18, 160));
    }

    @Override
    public boolean stillValid(Player player) {
        return mob == null || ThrallScreens.canOpen(player, mob);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var copy = stack.copy();
        if (index < thrallSlots) {
            if (!moveItemStackTo(stack, thrallSlots, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            if (gearSlots > 0) {
                var want = ThrallGear.slotFor(stack);
                for (int i = 0; i < GEAR.length && !moved; i++)
                    if (GEAR[i] == want && !slots.get(i).hasItem()) moved = moveItemStackTo(stack, i, i + 1, false);
            }
            if (!moved && !moveItemStackTo(stack, gearSlots, thrallSlots, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return copy;
    }

    /** The rename field: sets or clears the thrall's custom name, as a name tag does. Server side. */
    public void rename(String name) {
        if (mob == null) return;
        var clean = net.minecraft.SharedConstants.filterText(name).strip();   // no § codes or control characters, as the EditBox
        if (clean.length() > 50) clean = clean.substring(0, 50);
        mob.setCustomName(clean.isEmpty() ? null : net.minecraft.network.chat.Component.literal(clean));
        if (mob instanceof Mob m && !clean.isEmpty()) m.setPersistenceRequired();
    }

    // ---- live stats, as the client reads them ----

    public float health() { return data.get(HEALTH) / 10f; }
    public float maxHealth() { return data.get(MAX_HEALTH) / 10f; }
    public int armour() { return data.get(ARMOUR); }
    /** The thrall's attack damage, or -1 when it has no attack. */
    public float attack() { return data.get(ATTACK) / 10f; }
    public float speed() { return data.get(SPEED) / 1000f; }
    /** The held hexblade's energy left, or -1 when the thrall holds none. */
    public int energy() { return data.get(ENERGY); }
    public int maxEnergy() { return data.get(MAX_ENERGY); }
    public boolean awake() { return data.get(AWAKE) == 1; }
    /** The thrall's own reputation with its patron (0 without one). */
    public float reputation() { return data.get(REPUTATION) / 10f; }

    /** The hexblade a thrall holds (main hand first), or empty. */
    public static ItemStack hexblade(LivingEntity mob) {
        for (var hand : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND})
            if (mob.getItemBySlot(hand).getItem() instanceof HexbladeItem) return mob.getItemBySlot(hand);
        return ItemStack.EMPTY;
    }

    private static int s(double v) {
        return (int) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(v)));
    }

    /** The thrall's live numbers. */
    private static final class Stats implements ContainerData {
        private final LivingEntity mob;

        Stats(LivingEntity mob) {
            this.mob = mob;
        }

        @Override
        public int get(int i) {
            var blade = hexblade(mob);
            return switch (i) {
                case HEALTH -> s(mob.getHealth() * 10);
                case MAX_HEALTH -> s(mob.getMaxHealth() * 10);
                case ARMOUR -> s(mob.getArmorValue());
                case ATTACK -> mob.getAttribute(Attributes.ATTACK_DAMAGE) == null ? -1 : s(mob.getAttributeValue(Attributes.ATTACK_DAMAGE) * 10);
                case SPEED -> mob.getAttribute(Attributes.MOVEMENT_SPEED) == null ? 0 : s(mob.getAttributeValue(Attributes.MOVEMENT_SPEED) * 1000);
                case ENERGY -> blade.isEmpty() ? -1 : s(((HexbladeItem) blade.getItem()).energyLeft(blade));
                case MAX_ENERGY -> blade.isEmpty() ? -1 : s(blade.getMaxDamage());
                case AWAKE -> blade.isEmpty() ? -1 : HexbladeItem.isAwakened(blade) ? 1 : 0;
                case REPUTATION -> {
                    var god = com.bluelotuscoding.eidolonunchained.patron.Patrons.patronOf(mob);
                    yield god == null ? 0 : s(com.bluelotuscoding.eidolonunchained.patron.Patrons.mobReputation(mob, god) * 10);
                }
                default -> 0;
            };
        }

        @Override
        public void set(int i, int value) {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    }

    /** The mob's equipment as a container, so equipment slots are ordinary menu slots; given gear always drops. */
    private static final class Equipment implements Container {
        private final Mob mob;

        Equipment(Mob mob) {
            this.mob = mob;
        }

        @Override public int getContainerSize() { return GEAR.length; }
        @Override public boolean isEmpty() { for (var s : GEAR) if (!mob.getItemBySlot(s).isEmpty()) return false; return true; }
        @Override public ItemStack getItem(int i) { return mob.getItemBySlot(GEAR[i]); }
        @Override public ItemStack removeItem(int i, int count) { return removeItemNoUpdate(i); }   // one piece per slot

        @Override
        public ItemStack removeItemNoUpdate(int i) {
            var old = mob.getItemBySlot(GEAR[i]);
            if (!old.isEmpty()) ThrallGear.set(mob, GEAR[i], ItemStack.EMPTY);
            return old;
        }

        @Override public void setItem(int i, ItemStack stack) { ThrallGear.set(mob, GEAR[i], stack); }
        @Override public void setChanged() { }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public void clearContent() { for (int i = 0; i < GEAR.length; i++) removeItemNoUpdate(i); }
    }

    /** An equipment slot: only what the thrall may wear or hold there, one piece. */
    private static final class GearSlot extends Slot {
        private final int index;

        GearSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
            this.index = index;
            if (EMPTY_ICONS[index] != null) setBackground(InventoryMenu.BLOCK_ATLAS, EMPTY_ICONS[index]);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return ThrallGear.slotFor(stack) == GEAR[index];
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }

    public boolean hasGear() {
        return gearSlots > 0;
    }
}
