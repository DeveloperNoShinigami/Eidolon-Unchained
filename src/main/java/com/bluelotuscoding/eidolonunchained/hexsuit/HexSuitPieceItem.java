package com.bluelotuscoding.eidolonunchained.hexsuit;

import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * One piece of a scripted hex suit: KubeJS's armour item (tier, protection, attributes) plus its suit id. Armour effects
 * of the suit live on the focus ({@link HexFocusItem}); the GeckoLib look is the suit's {@code .geoModel}, drawn per piece
 * by the same model with only this slot's bones, the four pieces animated by their own awakened flag ({@link HexSuits}).
 */
public class HexSuitPieceItem extends ArmorItem implements GeoItem {
    private final ResourceLocation suit;
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final Multimap<ResourceLocation, AttributeModifier> extras;
    private volatile Multimap<Attribute, AttributeModifier> merged;

    public HexSuitPieceItem(ResourceLocation suit, ArmorMaterial material, Type type, Properties props, Multimap<ResourceLocation, AttributeModifier> extras) {
        super(material, type, props);
        this.suit = suit;
        this.extras = extras;
    }

    public ResourceLocation suit() {
        return suit;
    }

    /** The attribute ids of this piece's {@code .modifyAttribute}, for the load-time check. */
    public java.util.Collection<ResourceLocation> extraAttributes() {
        return extras.keySet();
    }

    private @Nullable ResourceLocation geoModel() {
        var s = HexSuits.find(suit);
        return s == null || s.focus() == null ? null : s.focus().settings().geoModel;
    }

    /** The armour's own modifiers plus KubeJS's .modifyAttribute on the piece (resolved on first use, when every attribute is registered). */
    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        var base = super.getDefaultAttributeModifiers(slot);
        if (slot != getEquipmentSlot() || extras.isEmpty()) return base;
        if (merged == null) {
            Multimap<Attribute, AttributeModifier> all = ArrayListMultimap.create(base);     // built on the side, published whole: other threads never see it half filled
            extras.forEach((id, m) -> {
                var attribute = ForgeRegistries.ATTRIBUTES.getValue(id);
                if (attribute != null) all.put(attribute, m);        // an unknown id is reported at load (HexSuits.problems)
            });
            merged = ImmutableMultimap.copyOf(all);
        }
        return merged;
    }

    // ---- GeckoLib look (only when the suit has a geoModel) ----

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        var geo = geoModel();
        if (geo == null) return;
        controllers.add(com.bluelotuscoding.eidolonunchained.hexblade.HexbladeGeo.controller(this, HexSuitGeo.animations(geo),
                geo.getPath().substring(geo.getPath().lastIndexOf('/') + 1), HexSuits::awakenedWorn).setParticleKeyframeHandler(event -> {
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level instanceof ServerLevel sl && HexSuits.isAwakened(stack) && !(entity instanceof Player p && p.getItemBySlot(getEquipmentSlot()) == stack))
            HexSuits.stripFlag(stack);      // a piece that left the body does not keep the spirit flag (HexSuits.tick only rewrites worn slots)
        if (level instanceof ServerLevel sl && geoModel() != null) GeoItem.getOrAssignId(stack, sl);   // each piece animates on its own
    }

    /** A piece dropped (Q, a death drop) never passes a player's inventory tick: clear its flag as it lies there. */
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide && HexSuits.isAwakened(stack)) HexSuits.stripFlag(stack);
        return false;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {           // runs in the Item constructor: read the suit lazily
            private GeoArmorRenderer<?> renderer;

            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                var geo = geoModel();
                if (geo == null) return original;
                if (renderer == null) renderer = new com.bluelotuscoding.eidolonunchained.client.HexSuitRenderer(geo);
                renderer.prepForRender(entity, stack, slot, original);
                return renderer;
            }
        });
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        var deity = HexSuits.find(suit) == null ? null : HexSuits.find(suit).deity();
        if (deity != null) tooltip.add(Component.translatable("eidolonunchained.hexsuit.piece", Patrons.deityName(deity)).withStyle(ChatFormatting.GOLD));
        if (FMLEnvironment.dist == Dist.CLIENT && com.bluelotuscoding.eidolonunchained.client.HexSuitRenderer.wornByLocalPlayer(stack)) tooltip.add(Component.translatable("eidolonunchained.hexsuit.spirit").withStyle(ChatFormatting.AQUA));
    }
}
