package com.bluelotuscoding.eidolonunchained.api;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import dev.latvian.mods.kubejs.typings.Info;
import elucent.eidolon.api.ritual.IncenseRitual;
import elucent.eidolon.registries.IncenseRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@code EidolonUnchained.incense('mypack:grave_incense').item('mypack:grave_incense').duration(t).color(r,g,b)
 * .range(n).effect(id, amplifier).onTick(fn)} - ends in {@code IncenseRegistry.register(item, id, ...)}. Put the item in a
 * censer and light it with flint and steel. Like Eidolon's potion incenses, effects go to every living entity in range
 * once a second while it burns. The item is an ordinary item the script registers.
 */
public final class IncenseBuilder {
    public interface IncenseTick {
        void tick(Level level, BlockPos pos, int age);
    }

    record Effect(ResourceLocation id, int amplifier, int duration) {
    }

    final ResourceLocation id;
    ResourceLocation item;
    int duration = 800;
    int color = Ids.rgb(255, 128, 77);
    int range = 10;
    final List<Effect> effects = new ArrayList<>();
    IncenseTick onTick;

    IncenseBuilder(ResourceLocation id) {
        this.id = id;
        EURegistry.declare(EURegistry.Stage.INCENSE, id, "incense", this::register);
    }

    @Info("The item that goes in the censer (any registered item, e.g. one this script registers)")
    public IncenseBuilder item(String itemId) {
        this.item = Ids.of(itemId, "item");
        return this;
    }

    @Info("Burn time in ticks (default 800, as Eidolon's prayer incense)")
    public IncenseBuilder duration(int ticks) {
        this.duration = ticks;
        return this;
    }

    @Info("Flame colour of the smoke")
    public IncenseBuilder color(int r, int g, int b) {
        this.color = Ids.rgb(r, g, b);
        return this;
    }

    public IncenseBuilder color(int packedRgb) {
        this.color = Ids.rgb(packedRgb);
        return this;
    }

    @Info("Reach in blocks around the censer (default 10, as Eidolon's)")
    public IncenseBuilder range(int blocks) {
        this.range = blocks;
        return this;
    }

    @Info("An effect (id, amplifier) given to living entities in range every second; it lasts 10 seconds")
    public IncenseBuilder effect(String effectId, int amplifier) {
        return effect(effectId, amplifier, 200);
    }

    @Info("The same with its duration in ticks")
    public IncenseBuilder effect(String effectId, int amplifier, int durationTicks) {
        effects.add(new Effect(Ids.of(effectId, "effect"), amplifier, durationTicks));
        return this;
    }

    @Info("(level, pos, age) => ..., every server tick while it burns; pos is the censer, age the ticks burned")
    public IncenseBuilder onTick(IncenseTick fn) {
        this.onTick = fn;
        return this;
    }

    private void register(ResourceLocation id) {
        if (item == null) throw new IllegalStateException("incense '" + id + "' has no .item(...)");
        if (!ForgeRegistries.ITEMS.containsKey(item)) throw new IllegalStateException("incense '" + id + "': unknown item '" + item + "'");
        if (effects.isEmpty() && onTick == null) throw new IllegalStateException("incense '" + id + "' has no .effect(...) or .onTick(...)");
        if (duration <= 0) throw new IllegalStateException("incense '" + id + "': duration must be positive");
        var resolved = new ArrayList<MobEffect>();
        for (var e : effects) {
            if (!ForgeRegistries.MOB_EFFECTS.containsKey(e.id())) throw new IllegalStateException("incense '" + id + "': unknown effect '" + e.id() + "'");
            resolved.add(ForgeRegistries.MOB_EFFECTS.getValue(e.id()));
        }
        var spec = new Spec(duration, color, range, List.copyOf(effects), List.copyOf(resolved), onTick);
        IncenseRegistry.register(ForgeRegistries.ITEMS.getValue(item), id, () -> new ScriptedIncense(id, spec));
    }

    record Spec(int duration, int color, int range, List<Effect> effects, List<MobEffect> mobEffects, IncenseTick onTick) {
    }

    /** EU abstraction: an IncenseRitual whose effects and tick body come from a script. */
    public static final class ScriptedIncense extends IncenseRitual {
        private static final Set<ResourceLocation> FAILED = ConcurrentHashMap.newKeySet();
        private final Spec spec;

        ScriptedIncense(ResourceLocation id, Spec spec) {
            super(spec.duration(), id);
            this.spec = spec;
        }

        @Override
        protected int range() {
            return spec.range();
        }

        @Override
        public float getRed() {
            return ((spec.color() >> 16) & 0xFF) / 255f;
        }

        @Override
        public float getGreen() {
            return ((spec.color() >> 8) & 0xFF) / 255f;
        }

        @Override
        public float getBlue() {
            return (spec.color() & 0xFF) / 255f;
        }

        @Override
        public void tickEffect(int age) {
            Level level = censer.getLevel();
            BlockPos pos = censer.getBlockPos();
            if (level == null) return;
            if (age % 20 == 0 && !spec.effects().isEmpty()) {
                for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(range()))) {
                    for (int i = 0; i < spec.effects().size(); i++) {
                        var e = spec.effects().get(i);
                        entity.addEffect(new MobEffectInstance(spec.mobEffects().get(i), e.duration(), e.amplifier()));
                    }
                }
            }
            if (spec.onTick() != null) {
                try {
                    spec.onTick().tick(level, pos, age);
                } catch (RuntimeException ex) {
                    if (FAILED.add(registryName))
                        EidolonUnchained.LOGGER.error("incense '{}' onTick threw (logged once): {}", registryName, ex.toString());
                }
            }
        }
    }
}
