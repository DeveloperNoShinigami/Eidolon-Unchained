package com.bluelotuscoding.eidolonunchained.book;

import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeGeo;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Consumer;

/**
 * KubeJS item type {@code 'eidolonunchained:codex_book'}: right click opens a codex book (tabs declared
 * {@code .book(id)}). With {@code .geoModel('ns:name')} it is a GeckoLib book whose clips follow the book:
 * {@code closed} (loop) → {@code open} → {@code opened} (loop, while its codex is on screen) → {@code close} → {@code closed}.
 */
public class CodexBookItem extends Item implements GeoItem {
    /** GeckoLib id of the stack whose codex is on screen (client), so only that copy plays its open clips. */
    public static volatile long openStack = Long.MIN_VALUE;

    private final ResourceLocation book;
    private final @Nullable ResourceLocation geoModel;
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public CodexBookItem(ResourceLocation book, @Nullable ResourceLocation geoModel, Properties props) {
        super(props);
        this.book = book;
        this.geoModel = geoModel;
    }

    public ResourceLocation book() {
        return book;
    }

    public @Nullable ResourceLocation geoModel() {
        return geoModel;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            long id = GeoItem.getId(stack);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                com.bluelotuscoding.eidolonunchained.client.EUCodex.openBook(book);
                if (com.bluelotuscoding.eidolonunchained.client.EUCodex.bookOpen()) openStack = id;
            });
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (geoModel != null && level instanceof ServerLevel sl) GeoItem.getOrAssignId(stack, sl);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        if (geoModel == null) return;
        String name = geoModel.getPath().substring(geoModel.getPath().lastIndexOf('/') + 1);
        String clip = "animation." + name + ".";
        RawAnimation open = RawAnimation.begin().thenPlay(clip + "open").thenLoop(clip + "opened");
        RawAnimation close = RawAnimation.begin().thenPlay(clip + "close").thenLoop(clip + "closed");
        RawAnimation closed = RawAnimation.begin().thenLoop(clip + "closed");
        boolean[] changed = {false};
        Boolean[] first = {null};
        controllers.add(new AnimationController<>(this, "book", 2, state -> {
            var stack = state.getData(DataTickets.ITEMSTACK);    // inventory icons stay closed (own manager, see CodexBookRenderer)
            boolean isOpen = stack != null && GeoItem.getId(stack) == openStack
                    && state.getData(DataTickets.ITEM_RENDER_PERSPECTIVE) != ItemDisplayContext.GUI;
            if (first[0] == null) first[0] = isOpen;
            else if (isOpen != first[0]) changed[0] = true;
            return state.setAndContinue(changed[0] ? (isOpen ? open : close) : closed);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {           // runs in the Item constructor: read fields lazily
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (geoModel == null) return IClientItemExtensions.super.getCustomRenderer();
                if (renderer == null) renderer = new com.bluelotuscoding.eidolonunchained.client.CodexBookRenderer(geoModel);
                return renderer;
            }

            @Override
            public net.minecraft.client.model.HumanoidModel.ArmPose getArmPose(net.minecraft.world.entity.LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return com.bluelotuscoding.eidolonunchained.client.CodexBookHands.reading(entity, stack)
                        ? com.bluelotuscoding.eidolonunchained.client.CodexBookHands.READ : null;
            }
        });
    }

    /** Same file layout as a hexblade's geoModel. */
    static ResourceLocation displayModel(ResourceLocation geoModel) {
        return HexbladeGeo.displayModel(geoModel);
    }
}
