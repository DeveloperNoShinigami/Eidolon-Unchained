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
import net.minecraft.world.item.ItemDisplayContext;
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
 * client: {@code {prophecy, owner, owner_name, clue, labels:[json…], counts, progress, done}}. Opened unsealed by its
 * owner it also carries {@code open_at} (the game time it is done), {@code open_len} (ticks) and {@code letter} (the
 * prophecy's lines, component json), and every client plays the same sequence from them (see SealedLetterRenderer): the
 * seal cracks and the sheet unfolds ({@link #UNFOLD}), an unseen hand writes the prophecy on the page ({@link #writeTicks}),
 * a flash ({@link #FLASH}), it burns ({@link #BURN}); then the server fulfils the prophecy and the letter becomes its
 * research notes. Its prophecy counts whether or not it is carried; burning the dropped letter (fire, lava or an
 * explosion, while its owner is online) loses the prophecy for good, unless it was already being read. A letter lost any
 * other way is written again by the Seer on the owner's next talk with him.
 */
public final class SealedLetterItem extends Item implements GeoItem {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, EidolonUnchained.MOD_ID);
    public static final RegistryObject<SealedLetterItem> LETTER = ITEMS.register("sealed_letter", SealedLetterItem::new);
    /** The open sequence, in ticks: the open clip (36 frames at 24 fps), the finished page held to be read (3 s), the words' flash (the Seer's foresee sign, ~1.29 s), the burn. */
    public static final int UNFOLD = 30, HOLD = 60, FLASH = 26, BURN = 24;
    /** Where the opening letter is held in third person: this share of the holder's height, this far forward of the body. */
    public static final float HELD_HEIGHT = 0.58F, HELD_FORWARD = 0.6F;   // at the fists of CodexBookHands.READ

    /** The hand writes about a character a tick, never quicker than 3 s nor slower than 5 s; nothing to write, no wait. */
    public static int writeTicks(int chars) {
        return chars == 0 ? 0 : net.minecraft.util.Mth.clamp(chars, 60, 100);
    }

    /** Ticks since the letter was opened (fractional with the frame's partial tick). */
    public static float openAge(ItemStack stack, long gameTime, float partialTick) {
        var tag = stack.getTag();
        return gameTime + partialTick - (tag.getLong("open_at") - tag.getInt("open_len"));
    }

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public SealedLetterItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    public static boolean isOpening(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains("open_at");
    }

    /**
     * Like the hexblade's awakened flag: the stack's own data picks the clip, so every viewer sees it open. Inventory
     * slots and item frames always show it sealed (their own animation instance, see SealedLetterRenderer).
     */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation sealed = RawAnimation.begin().thenLoop("animation.sealed_letter.sealed");
        RawAnimation open = RawAnimation.begin().thenPlayAndHold("animation.sealed_letter.open");
        controllers.add(new Seeking(this, state -> {
            var stack = state.getData(DataTickets.ITEMSTACK);
            var view = state.getData(DataTickets.ITEM_RENDER_PERSPECTIVE);
            boolean icon = view == ItemDisplayContext.GUI || view == ItemDisplayContext.FIXED;
            boolean opening = !icon && stack != null && isOpening(stack);
            return state.setAndContinue(opening ? open : sealed);
        }));
    }

    /** The letter's controller: a newly started clip begins {@code skip} ticks in (set by SealedLetterRenderer each frame). */
    public static final class Seeking extends AnimationController<SealedLetterItem> {
        public double skip;

        Seeking(SealedLetterItem item, AnimationStateHandler<SealedLetterItem> handler) {
            super(item, "letter", 0, handler);
        }

        @Override
        protected double adjustTick(double tick) {
            // only the reset that starts a clip running (the transition's reset must return 0, or the clip is never polled)
            if (!shouldResetTick || getAnimationState() != State.RUNNING || skip <= 0) return super.adjustTick(tick);
            super.adjustTick(tick);
            tickOffset -= skip;
            return skip;
        }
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
                if (renderer == null) renderer = new com.bluelotuscoding.eidolonunchained.client.SealedLetterRenderer();
                return renderer;
            }

            @Override                                                     // opening, it is held up in both hands, as the codex book is read
            public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(net.minecraft.world.entity.LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return isOpening(stack) ? com.bluelotuscoding.eidolonunchained.client.CodexBookHands.READ : null;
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
        if (stack.hasTag()) GeoItem.getOrAssignId(stack, sp.serverLevel());   // letters from before GeckoLib, or from /give
        if (isOpening(stack)) {
            if (!sp.getUUID().equals(owner(stack))) return;            // only its owner's hands finish it
            long left = stack.getTag().getLong("open_at") - level.getGameTime();
            if (left <= 0) finishOpening(sp, stack);
            else if (left <= BURN) burning(sp, left);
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
        var id = prophecyOf(stack);
        if (id == null) return InteractionResultHolder.fail(stack);
        boolean mine = player.getUUID().equals(owner(stack));
        if (!(player instanceof ServerPlayer sp)) {                    // the client guesses what the server will answer
            if (!mine || !stack.getTag().getBoolean("done")) return InteractionResultHolder.fail(stack);
            return isOpening(stack) ? InteractionResultHolder.consume(stack) : InteractionResultHolder.success(stack);
        }
        if (!mine) {
            player.displayClientMessage(Component.translatable("eidolonunchained.letter.not_yours"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (isOpening(stack)) return InteractionResultHolder.consume(stack);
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
        // what the hand will write, resolved on each client (lang keys) with the owner's name for %s
        var lines = new ListTag();
        int chars = 0;
        for (var line : p.letterText()) {
            var text = Component.translatableWithFallback(line, line, Component.literal(sp.getGameProfile().getName()));
            lines.add(StringTag.valueOf(Component.Serializer.toJson(text)));
            chars += text.getString().length();
        }
        int len = UNFOLD + writeTicks(chars) + HOLD + FLASH + BURN;
        var tag = stack.getTag();
        tag.put("letter", lines);
        tag.putInt("open_len", len);
        tag.putLong("open_at", level.getGameTime() + len);              // the sequence plays; inventoryTick hands over the notes
        return InteractionResultHolder.success(stack);
    }

    /**
     * The burn: a little ash and smoke off the letter between its holder's hands, for everyone near but its owner (the
     * embers on the page are the fire; nothing on the reader's face). It stops early so little drifts on once it is gone.
     */
    private static void burning(ServerPlayer sp, long left) {
        var level = sp.serverLevel();
        if (left == BURN) level.playSound(null, sp.blockPosition(), net.minecraft.sounds.SoundEvents.FIRECHARGE_USE, net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 1.3F);
        if (left <= 8) return;                                          // ponytail: vanilla ash/smoke live 8-40 ticks, a few may outlast the paper
        float yaw = sp.yBodyRot * net.minecraft.util.Mth.DEG_TO_RAD;
        var at = sp.position().add(-net.minecraft.util.Mth.sin(yaw) * HELD_FORWARD, sp.getBbHeight() * HELD_HEIGHT, net.minecraft.util.Mth.cos(yaw) * HELD_FORWARD);
        for (var viewer : level.players()) {
            if (viewer == sp) continue;
            level.sendParticles(viewer, net.minecraft.core.particles.ParticleTypes.ASH, false, at.x, at.y + 0.1, at.z, 1, 0.1, 0.12, 0.03, 0.0);
            if (left % 4 == 0) level.sendParticles(viewer, net.minecraft.core.particles.ParticleTypes.SMOKE, false, at.x, at.y + 0.2, at.z, 1, 0.08, 0.05, 0.03, 0.005);
        }
    }

    /**
     * The sequence has played: this letter (wherever it is in the inventory) becomes its research notes and the prophecy
     * is fulfilled. Given up, reset or already read from another copy meanwhile, it is an empty envelope and goes.
     */
    private static void finishOpening(ServerPlayer sp, ItemStack stack) {
        var inv = sp.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i) == stack) {
                inv.setItem(i, read(sp, stack));
                return;
            }
        }
    }

    /** Fulfils the letter's prophecy if it is still its owner's to fulfil; returns the notes (or nothing). */
    private static ItemStack read(ServerPlayer owner, ItemStack stack) {
        var id = prophecyOf(stack);
        var p = id == null ? null : Seers.find(id);
        if (p == null || !Tasks.isActive(owner, id) || !Tasks.isDone(owner, id)) return ItemStack.EMPTY;
        var notes = p.research != null ? Discovery.notes(p.research) : ItemStack.EMPTY;
        p.fulfil(owner);
        return notes;
    }

    /**
     * Burnt (fire, lava) or blown up as a dropped item: the prophecy is lost for good. Anything else that destroys it
     * (a cactus, the void) only loses the paper; the Seer writes the owner a new one. A letter its owner was already
     * reading is read: the notes go to the owner.
     */
    @Override
    public void onDestroyed(ItemEntity entity, net.minecraft.world.damagesource.DamageSource source) {
        var stack = entity.getItem();
        var id = prophecyOf(stack);
        var ownerId = owner(stack);
        if (id == null || ownerId == null || entity.level().getServer() == null) return;
        var owner = entity.level().getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null || !owner.isAlive()) return;                 // ponytail: an offline or dead owner keeps it; add a pending-loss list if it matters
        if (isOpening(stack)) {
            var notes = read(owner, stack);
            if (!notes.isEmpty() && !owner.getInventory().add(notes)) owner.drop(notes, false);
            if (!notes.isEmpty() || !Tasks.isActive(owner, id)) return;
        }
        if (!source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) && !source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) return;
        if (!Tasks.drop(owner, id)) return;
        Tasks.markLost(owner, id);
        Seers.release(owner, id);
        owner.displayClientMessage(Component.translatable("eidolonunchained.letter.burnt").withStyle(ChatFormatting.DARK_RED), false);
    }

    @Override
    public int getEntityLifespan(ItemStack stack, Level level) {
        return Integer.MAX_VALUE;                                      // a dropped letter waits; only fire or the void ends it
    }
}
