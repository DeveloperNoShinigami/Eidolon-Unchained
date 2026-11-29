package com.bluelotuscoding.eidolonunchained.seer;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.condition.Discovery;
import com.bluelotuscoding.eidolonunchained.task.Tasks;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The Seer's sealed letter (a plain item; Eidolon's parchment texture, glinting once unsealed). It belongs to one player
 * and carries what its tooltip needs on any client: {@code {prophecy, owner, owner_name, clue, labels:[json…], counts, progress, done}}.
 * Its prophecy counts whether or not it is carried; opening it unsealed fulfils the prophecy; burning the dropped letter
 * (fire, lava or an explosion, while its owner is online) loses the prophecy for good. A letter lost any other way is
 * written again by the Seer on the owner's next talk with him.
 */
public final class SealedLetterItem extends Item {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, EidolonUnchained.MOD_ID);
    public static final RegistryObject<SealedLetterItem> LETTER = ITEMS.register("sealed_letter", SealedLetterItem::new);

    public SealedLetterItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    public static ItemStack create(ServerPlayer owner, Prophecy p) {
        var stack = new ItemStack(LETTER.get());
        var tag = stack.getOrCreateTag();
        tag.putString("prophecy", p.id.toString());
        tag.putUUID("owner", owner.getUUID());
        tag.putString("owner_name", owner.getGameProfile().getName());
        tag.putString("clue", p.clue);
        var labels = new ListTag();
        var counts = new int[p.objectives.size()];
        for (int i = 0; i < counts.length; i++) {
            labels.add(StringTag.valueOf(Component.Serializer.toJson(p.objectives.get(i).label())));
            counts[i] = p.objectives.get(i).count();
        }
        tag.put("labels", labels);
        tag.putIntArray("counts", counts);
        tag.putIntArray("progress", java.util.Arrays.copyOf(Tasks.progress(owner, p.id), counts.length));   // a reissued letter shows where it stands
        tag.putBoolean("done", Tasks.isDone(owner, p.id));
        return stack;
    }

    /** Does the player carry a letter of theirs for this prophecy? */
    public static boolean has(Player player, ResourceLocation id) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (isLetter(inv.getItem(i), player, id)) return true;
        return false;
    }

    public static @Nullable ResourceLocation prophecyOf(ItemStack stack) {
        return stack.getItem() instanceof SealedLetterItem && stack.hasTag() ? ResourceLocation.tryParse(stack.getTag().getString("prophecy")) : null;
    }

    public static @Nullable UUID owner(ItemStack stack) {
        return stack.hasTag() && stack.getTag().hasUUID("owner") ? stack.getTag().getUUID("owner") : null;
    }

    private static boolean isLetter(ItemStack stack, Player player, ResourceLocation id) {
        return id.equals(prophecyOf(stack)) && player.getUUID().equals(owner(stack));
    }

    /** The player's letters for this prophecy show the new progress. */
    public static void update(ServerPlayer player, ResourceLocation id, int[] progress, boolean done) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var stack = inv.getItem(i);
            if (!isLetter(stack, player, id)) continue;
            stack.getTag().putIntArray("progress", progress);
            stack.getTag().putBoolean("done", done);
        }
    }

    public static void removeAll(Player player, ResourceLocation id) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (isLetter(inv.getItem(i), player, id)) inv.setItem(i, ItemStack.EMPTY);
    }

    /** A letter back in its owner's inventory (from a chest, a pickup) catches up with the progress made meanwhile. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (level.isClientSide || entity.tickCount % 20 != 0 || !(entity instanceof ServerPlayer sp)) return;
        var id = prophecyOf(stack);
        if (id == null || !sp.getUUID().equals(owner(stack)) || !Tasks.isActive(sp, id)) return;
        var tag = stack.getTag();
        int[] progress = java.util.Arrays.copyOf(Tasks.progress(sp, id), tag.getIntArray("counts").length);
        boolean done = Tasks.isDone(sp, id);
        if (java.util.Arrays.equals(progress, tag.getIntArray("progress")) && done == tag.getBoolean("done")) return;
        tag.putIntArray("progress", progress);
        tag.putBoolean("done", done);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean("done");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        var tag = stack.getTag();
        if (tag == null) return;
        tooltip.add(Component.translatable("eidolonunchained.letter.for", tag.getString("owner_name")).withStyle(ChatFormatting.DARK_PURPLE));
        var clue = tag.getString("clue");
        tooltip.add(Component.translatableWithFallback(clue, clue).withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        var labels = tag.getList("labels", Tag.TAG_STRING);
        int[] counts = tag.getIntArray("counts"), progress = tag.getIntArray("progress");
        for (int i = 0; i < labels.size(); i++) {
            Component label = Component.Serializer.fromJson(labels.getString(i));
            if (label == null) continue;
            int n = i < progress.length ? progress[i] : 0, c = i < counts.length ? counts[i] : 1;
            var line = Component.literal(" - ").append(label);
            if (c > 1) line.append(" " + Math.min(n, c) + "/" + c);
            tooltip.add(line.withStyle(n >= c ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
        }
        if (tag.getBoolean("done")) tooltip.add(Component.translatable("eidolonunchained.letter.open").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.success(stack);
        var id = prophecyOf(stack);
        if (id == null) return InteractionResultHolder.fail(stack);
        if (!player.getUUID().equals(owner(stack))) {
            player.displayClientMessage(Component.translatable("eidolonunchained.letter.not_yours"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!Tasks.isActive(sp, id)) {                                 // given up, burnt or reset: an empty envelope
            player.displayClientMessage(Component.translatable("eidolonunchained.letter.empty"), true);
            return InteractionResultHolder.success(ItemStack.EMPTY);
        }
        if (!Tasks.isDone(sp, id)) {
            player.displayClientMessage(Component.translatable("eidolonunchained.letter.sealed"), true);
            return InteractionResultHolder.fail(stack);
        }
        var p = Seers.find(id);
        if (p == null) {
            player.displayClientMessage(Component.translatable("eidolonunchained.letter.unknown"), true);
            return InteractionResultHolder.fail(stack);
        }
        level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, net.minecraft.sounds.SoundSource.PLAYERS, 1, 1);
        var result = p.research == null ? ItemStack.EMPTY : Discovery.notes(p.research);
        p.fulfil(sp);
        return InteractionResultHolder.success(result);
    }

    /**
     * Burnt (fire, lava) or blown up as a dropped item: the prophecy is lost for good. Anything else that destroys it
     * (a cactus, the void) only loses the paper; the Seer writes the owner a new one.
     */
    @Override
    public void onDestroyed(ItemEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        if (!source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) && !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return;
        var stack = entity.getItem();
        var id = prophecyOf(stack);
        var ownerId = owner(stack);
        if (id == null || ownerId == null || entity.level().getServer() == null) return;
        var owner = entity.level().getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null || !Tasks.drop(owner, id)) return;          // ponytail: offline owner keeps it; add a pending-loss list if it matters
        Tasks.markLost(owner, id);
        Seers.release(owner, id);
        owner.displayClientMessage(Component.translatable("eidolonunchained.letter.burnt").withStyle(ChatFormatting.DARK_RED), false);
    }

    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return Integer.MAX_VALUE;                                      // a dropped letter waits; only fire or the void ends it
    }
}
