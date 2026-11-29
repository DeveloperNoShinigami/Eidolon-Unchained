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
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The Seer's sealed letter, a GeckoLib item (geo/animations/textures {@code item/sealed_letter}, clips {@code sealed}
 * loop and {@code open} hold), glinting once unsealed. It belongs to one player and carries what its tooltip needs on any
 * client: {@code {prophecy, owner, owner_name, clue, labels:[json…], counts, progress, done}}, plus {@code open_at} (game
 * time) while it is being opened. Its prophecy counts whether or not it is carried; opening it unsealed plays the open clip
 * for {@link #OPEN_TICKS}, then fulfils the prophecy and becomes the research notes; burning the dropped letter (fire, lava
 * or an explosion, while its owner is online) loses the prophecy for good. A letter lost any other way is written again
 * by the Seer on the owner's next talk with him.
 */
public final class SealedLetterItem extends Item implements GeoItem {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, EidolonUnchained.MOD_ID);
    public static final RegistryObject<SealedLetterItem> LETTER = ITEMS.register("sealed_letter", SealedLetterItem::new);
    /** Length of the open clip (36 frames at 24 fps): the notes are handed over once it has played. */
    public static final int OPEN_TICKS = 30;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public SealedLetterItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    public static boolean isOpening(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains("open_at");
    }

    /** Like the hexblade's awakened flag: the stack's own data picks the clip, so every viewer sees it open. */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation sealed = RawAnimation.begin().thenLoop("animation.sealed_letter.sealed");
        RawAnimation open = RawAnimation.begin().thenPlayAndHold("animation.sealed_letter.open");
        controllers.add(new AnimationController<>(this, "letter", 0, state -> {
            var stack = state.getData(DataTickets.ITEMSTACK);
            return state.setAndContinue(stack != null && isOpening(stack) ? open : sealed);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new software.bernie.geckolib.renderer.GeoItemRenderer<SealedLetterItem>(
                        new software.bernie.geckolib.model.DefaultedItemGeoModel<>(new ResourceLocation(EidolonUnchained.MOD_ID, "sealed_letter")));
                return renderer;
            }
        });
    }

    /** Progress or opening updates rewrite the tag; only a different item in the hand re-equips. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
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
        GeoItem.getOrAssignId(stack, owner.serverLevel());                // its own animation state on every client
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
        if (level.isClientSide || !(entity instanceof ServerPlayer sp)) return;
        if (isOpening(stack)) {
            if (level.getGameTime() >= stack.getTag().getLong("open_at") && sp.getUUID().equals(owner(stack))) finishOpening(sp, stack);
            return;
        }
        if (entity.tickCount % 20 != 0) return;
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
        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.success(stack);  // the clip follows open_at
        if (isOpening(stack)) return InteractionResultHolder.consume(stack);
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
        stack.getTag().putLong("open_at", level.getGameTime() + OPEN_TICKS);   // the open clip plays; inventoryTick hands over the notes
        return InteractionResultHolder.success(stack);
    }

    /**
     * The open clip has played: the prophecy is fulfilled and this letter (wherever it is in the inventory) becomes its
     * research notes. Given up or reset meanwhile, it is an empty envelope and goes.
     */
    private static void finishOpening(ServerPlayer sp, ItemStack stack) {
        var id = prophecyOf(stack);
        var p = id == null ? null : Seers.find(id);
        var result = ItemStack.EMPTY;
        if (p != null && Tasks.isActive(sp, id) && Tasks.isDone(sp, id)) {
            if (p.research != null) result = Discovery.notes(p.research);
            p.fulfil(sp);
        }
        var inv = sp.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i) == stack) {
                inv.setItem(i, result);
                return;
            }
        }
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
