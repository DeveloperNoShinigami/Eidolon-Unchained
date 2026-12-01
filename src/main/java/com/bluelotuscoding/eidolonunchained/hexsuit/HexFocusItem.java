package com.bluelotuscoding.eidolonunchained.hexsuit;

import com.bluelotuscoding.eidolonunchained.api.condition.Condition;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The focus of a hex suit: carries everything the suit gives its wearer (see {@link HexSuits} for when it applies). */
public class HexFocusItem extends Item {
    public record Effect(ResourceLocation id, int amplifier) {
    }

    public record Attr(ResourceLocation id, double amount, AttributeModifier.Operation operation) {
    }

    /** Everything the builder decided. */
    public static final class Settings {
        public ResourceLocation suit;
        public ResourceLocation deity;
        public @Nullable ResourceLocation geoModel;     // GeckoLib look of the four pieces (HexSuitGeo); null = vanilla armour textures
        public final List<Effect> effects = new ArrayList<>();
        public final List<Attr> attributes = new ArrayList<>();
        public @Nullable Condition awakenWhen;           // null = an awakened hexblade of the suit's deity in a hand
        public HexSuits.@Nullable WornFn whileWorn;
    }

    private final Settings s;

    public HexFocusItem(Settings settings, Properties props) {
        super(props);
        this.s = settings;
    }

    public Settings settings() {
        return s;
    }

    public ResourceLocation suit() {
        return s.suit;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("eidolonunchained.hexsuit.focus", Patrons.deityName(s.deity)).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("eidolonunchained.hexsuit.focus_rule").withStyle(ChatFormatting.DARK_GRAY));
    }
}
