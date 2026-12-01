package com.bluelotuscoding.eidolonunchained.hexsuit;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.hexblade.HexbladeItem;
import elucent.eidolon.common.deity.Deities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Hex suits (D61): a set of four scripted armour pieces ({@link HexSuitPieceItem}) tied to one deity, with a matching
 * <em>focus</em> ({@link HexFocusItem}) that carries the suit's effects, attributes and options. Everything is read by suit
 * id. The rules, in one place:
 * <ul>
 *   <li><b>Worn</b>: all four pieces of one suit worn. The crest gem glows in the deity's colour while it is.</li>
 *   <li><b>Bonus</b>: worn, and the focus is carried: held in either hand or equipped in a Curios slot (the focus is tagged
 *       {@code curios:charm}, Eidolon's charm slot). The focus's effects and attributes apply only then and are removed the tick
 *       it stops holding.</li>
 *   <li><b>Spirit form</b>: worn, and the trigger holds: by default an awakened hexblade bound to the suit's deity in either
 *       hand ({@code .awakenWhen(condition)} on the focus replaces that). Every worn piece then carries
 *       {@code eidolonunchained:{v:1, hexsuit:{awakened:true}}} (rule C6), which the client animates and textures from.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class HexSuits {
    private static final Map<ResourceLocation, Suit> SUITS = new LinkedHashMap<>();
    private static final Map<Player, Suit> ACTIVE = new WeakHashMap<>();   // players whose bonus is applied (by entity: a respawn is a new one)
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /**
     * A suit's effects last this long and are re-given once they drop to {@link #REFRESH_BELOW}; they are ambient, which is how removal
     * tells them from the player's own. Night vision pulses and HUD icons blink at 200 ticks or fewer, so the refresh keeps them above that.
     */
    private static final int EFFECT_TICKS = 300;
    private static final int REFRESH_BELOW = EFFECT_TICKS - 40;
    private static final Map<String, Long> LAST_ERROR = new HashMap<>();   // script errors already logged, by suit + message (server thread)

    private HexSuits() {
    }

    /** What a suit's {@code .whileWorn} script gets: the wearer and whether the suit is in spirit form. */
    public interface WornFn {
        void on(Player wearer, boolean spirit);
    }

    /** One suit: its four pieces and its focus, collected from the items the scripts registered. */
    public static final class Suit {
        public final ResourceLocation id;
        public final Map<ArmorItem.Type, HexSuitPieceItem> pieces = new EnumMap<>(ArmorItem.Type.class);
        public final List<HexFocusItem> focuses = new ArrayList<>();

        public Suit(ResourceLocation id) {
            this.id = id;
        }

        public @Nullable HexFocusItem focus() {
            return focuses.isEmpty() ? null : focuses.get(0);
        }

        public @Nullable ResourceLocation deity() {
            var f = focus();
            return f == null ? null : f.settings().deity;
        }
    }

    // ---- registry (filled by the builders) ----

    public static Suit of(ResourceLocation id) {
        return SUITS.computeIfAbsent(id, Suit::new);
    }

    public static @Nullable Suit find(ResourceLocation id) {
        return SUITS.get(id);
    }

    public static Collection<Suit> all() {
        return SUITS.values();
    }

    /** What is wrong with a suit; empty when it is complete. Run once at common setup ({@link #validate()}). */
    public static List<String> problems(Suit s) {
        var out = problems(s.id, s.pieces.keySet(), s.focuses.stream().map(HexFocusItem::settings).toList());
        s.pieces.forEach((type, piece) -> out.addAll(attributeProblems(type.getName(), piece.extraAttributes())));
        return out;
    }

    /** The checks themselves, on plain data (a test cannot build items once the registries are frozen). */
    public static List<String> problems(ResourceLocation id, java.util.Set<ArmorItem.Type> pieces, List<HexFocusItem.Settings> focuses) {
        var out = new ArrayList<String>();
        for (var type : ArmorItem.Type.values()) if (!pieces.contains(type)) out.add("has no " + type.getName() + " (an 'eidolonunchained:hex_" + type.getName() + "' with .suit('" + id + "'))");
        if (focuses.isEmpty()) out.add("has no focus (an 'eidolonunchained:hex_focus' with .suit('" + id + "')): every hex suit needs one");
        if (focuses.size() > 1) out.add("has " + focuses.size() + " focus items; a suit has exactly one");
        if (!focuses.isEmpty()) {
            var set = focuses.get(0);
            if (Deities.find(set.deity) == null) out.add("is bound to unknown deity '" + set.deity + "'");
            for (var e : set.effects) {
                if (!ForgeRegistries.MOB_EFFECTS.containsKey(e.id())) out.add("has unknown effect '" + e.id() + "'");
                else if (effectProblem(e.id()) != null) out.add("has effect '" + e.id() + "' that " + effectProblem(e.id()));
            }
            for (var a : set.attributes) if (!ForgeRegistries.ATTRIBUTES.containsKey(a.id())) out.add("has unknown attribute '" + a.id() + "'");
        }
        return out;
    }
    /**
     * Why a suit cannot hold this effect, or null: an instant one (instant health, harming...) has no duration to keep up, and Health Boost
     * and Absorption redo their attribute change on every top-up (hearts lost, absorption refilled). Null too for an effect not registered (yet).
     */
    public static @Nullable String effectProblem(ResourceLocation effect) {
        var e = ForgeRegistries.MOB_EFFECTS.getValue(effect);
        if (e == null) return null;
        if (e.isInstantenous()) return "is instant: it has no duration to hold, pick one that lasts";
        if (e == MobEffects.HEALTH_BOOST || e == MobEffects.ABSORPTION) return "is topped up every few seconds, which resets its hearts: use .attribute('minecraft:generic.max_health', ...) for extra hearts (Absorption has no attribute in 1.20.1)";
        return null;
    }

    /** Attribute ids of a piece's {@code .modifyAttribute} (or any list) that are not registered, as problems of {@code what}. */
    public static List<String> attributeProblems(String what, Collection<ResourceLocation> ids) {
        var out = new ArrayList<String>();
        for (var id : ids) if (!ForgeRegistries.ATTRIBUTES.containsKey(id)) out.add("has unknown attribute '" + id + "' on its " + what);
        return out;
    }

    /** Common setup, after every declaration replayed: an incomplete or misbound suit stops the load with every problem listed. */
    public static void validate() {
        var all = new ArrayList<String>();
        for (var s : SUITS.values()) for (var p : problems(s)) all.add("hex suit '" + s.id + "' " + p);
        if (!all.isEmpty()) throw new IllegalStateException("Eidolon Unchained: " + String.join("; ", all));
    }

    // ---- state ----

    /** The suit whose four pieces the entity wears, or null. */
    public static @Nullable Suit worn(LivingEntity e) {
        ResourceLocation id = null;
        for (var slot : ARMOR) {
            if (!(e.getItemBySlot(slot).getItem() instanceof HexSuitPieceItem piece)) return null;
            if (id == null) id = piece.suit();
            else if (!id.equals(piece.suit())) return null;
        }
        return id == null ? null : SUITS.get(id);
    }

    /** The crest gem glows while the full set is worn. */
    public static boolean crestLit(LivingEntity e) {
        return worn(e) != null;
    }

    /** Full set worn and the focus held in a hand or equipped in a Curios slot. */
    public static boolean bonusActive(Player p) {
        var s = worn(p);
        return s != null && focusCarried(p, s);
    }

    /** Full set worn and the awakening trigger holds (as last written to the pieces by {@link #tick}: readable on the client). */
    public static boolean spiritForm(LivingEntity e) {
        return e instanceof Player && worn(e) != null && isAwakened(e.getItemBySlot(EquipmentSlot.CHEST));
    }

    /** The flag counts only on a piece a player wears in its own armour slot (a stale flag on a piece that left the body is ignored). */
    public static boolean awakenedWorn(ItemStack stack, @Nullable Entity wearer) {
        return isAwakened(stack) && stack.getItem() instanceof ArmorItem a && wearer instanceof Player p && p.getItemBySlot(a.getEquipmentSlot()) == stack;
    }

    public static boolean focusCarried(Player p, Suit s) {
        for (var hand : InteractionHand.values()) if (isFocus(p.getItemInHand(hand), s)) return true;
        return CuriosApi.getCuriosInventory(p).resolve().flatMap(h -> h.findFirstCurio(st -> isFocus(st, s))).isPresent();
    }

    private static boolean isFocus(ItemStack st, Suit s) {
        return st.getItem() instanceof HexFocusItem f && f.suit().equals(s.id);
    }

    /** The default trigger: an awakened hexblade bound to the suit's deity in either hand; the focus's {@code .awakenWhen} replaces it. */
    public static boolean awakenTrigger(Player p, Suit s) {
        var f = s.focus();
        if (f == null) return false;
        if (f.settings().awakenWhen != null) {
            try {
                return f.settings().awakenWhen.test(p);
            } catch (RuntimeException ex) {
                logOnce(s, "awakenWhen", ex);
                return false;
            }
        }
        for (var hand : InteractionHand.values()) {
            var st = p.getItemInHand(hand);
            if (st.getItem() instanceof HexbladeItem blade && s.deity().equals(blade.deity()) && HexbladeItem.isAwakened(st)) return true;
        }
        return false;
    }

    public static boolean isAwakened(ItemStack stack) {
        return !stack.isEmpty() && stack.hasTag() && stack.getTag().getCompound(EidolonUnchained.MOD_ID).getCompound("hexsuit").getBoolean("awakened");
    }

    /** Takes the suit's flag off a stack: its sub-tag, then the mod compound if only its version is left, then an empty tag, so the stack equals a fresh one again. */
    public static void stripFlag(ItemStack stack) {
        var tag = stack.getTag();
        if (tag == null || !tag.contains(EidolonUnchained.MOD_ID, 10)) return;
        var root = tag.getCompound(EidolonUnchained.MOD_ID);
        root.remove("hexsuit");
        if (root.isEmpty() || root.size() == 1 && root.contains("v")) tag.remove(EidolonUnchained.MOD_ID);
        if (tag.isEmpty()) stack.setTag(null);
    }

    private static void setAwakened(ItemStack stack, boolean awakened) {
        if (!awakened) {
            stripFlag(stack);
            return;
        }
        var root = stack.getOrCreateTag().getCompound(EidolonUnchained.MOD_ID);
        var hex = new CompoundTag();
        hex.putBoolean("awakened", awakened);
        root.putInt("v", 1);
        root.put("hexsuit", hex);
        stack.getOrCreateTag().put(EidolonUnchained.MOD_ID, root);
    }

    // ---- the tick ----

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer sp) tick(sp);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity());     // transient modifiers die with the entity
    }

    /**
     * One server tick for a player: keep the awakened flag of every worn piece true only while the full set is worn and the
     * trigger holds; apply or remove the focus's bonus; run {@code .whileWorn}. Public so tests drive it for a player that never ticks.
     */
    public static void tick(ServerPlayer p) {
        var suit = worn(p);
        boolean awake = suit != null && awakenTrigger(p, suit);
        for (var slot : ARMOR) {
            var st = p.getItemBySlot(slot);
            if (st.getItem() instanceof HexSuitPieceItem && isAwakened(st) != awake) setAwakened(st, awake);
        }
        var bonus = suit != null && focusCarried(p, suit) ? suit : null;
        var before = ACTIVE.get(p);
        if (before != null && before != bonus) remove(p, before);
        if (bonus == null) {
            ACTIVE.remove(p);
            return;
        }
        ACTIVE.put(p, bonus);
        apply(p, bonus, awake);
    }

    private static UUID uuid(Suit s, int index, ResourceLocation attribute) {
        return UUID.nameUUIDFromBytes((EidolonUnchained.MOD_ID + ":hexsuit:" + s.id + ":" + index + ":" + attribute).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static void apply(ServerPlayer p, Suit s, boolean spirit) {
        var set = s.focus().settings();
        for (int i = 0; i < set.attributes.size(); i++) {
            var a = set.attributes.get(i);
            var instance = p.getAttribute(ForgeRegistries.ATTRIBUTES.getValue(a.id()));
            var id = uuid(s, i, a.id());
            if (instance != null && instance.getModifier(id) == null) instance.addTransientModifier(new AttributeModifier(id, "Hex suit " + s.id, a.amount(), a.operation()));
        }
        for (var e : set.effects) {
            var effect = ForgeRegistries.MOB_EFFECTS.getValue(e.id());
            var current = p.getEffect(effect);
            // give it when absent or weaker (vanilla keeps a weaker potion of the player's hidden under it), and top up the suit's own instance. That is the one that is as strong and short:
            // vanilla's update() makes it non-ambient when a player's potion is added over it, so a non-ambient one at 300 ticks or fewer is topped up too (the re-add makes it ambient again)
            if (current == null || current.getAmplifier() < e.amplifier()
                    || current.getAmplifier() == e.amplifier() && !current.isInfiniteDuration() && current.getDuration() <= EFFECT_TICKS
                    && (!current.isAmbient() || current.getDuration() <= REFRESH_BELOW))
                p.addEffect(new MobEffectInstance(effect, EFFECT_TICKS, e.amplifier(), true, false, true));
        }
        if (set.whileWorn != null) {
            try {
                set.whileWorn.on(p, spirit);
            } catch (RuntimeException ex) {
                logOnce(s, "whileWorn", ex);
            }
        }
    }

    /** A script error is logged once a minute per suit, hook and message, not every tick. */
    private static void logOnce(Suit s, String hook, RuntimeException ex) {
        var key = s.id + "|" + hook + "|" + ex.getClass().getName();
        long now = System.currentTimeMillis();
        var last = LAST_ERROR.get(key);
        if (last != null && now - last < 60_000) return;
        if (LAST_ERROR.size() > 100) LAST_ERROR.clear();
        LAST_ERROR.put(key, now);
        EidolonUnchained.LOGGER.error("hex suit '{}' {} threw: {}", s.id, hook, ex.toString());
    }

    private static void remove(ServerPlayer p, Suit s) {
        var set = s.focus().settings();
        for (int i = 0; i < set.attributes.size(); i++) {
            var a = set.attributes.get(i);
            var instance = p.getAttribute(ForgeRegistries.ATTRIBUTES.getValue(a.id()));
            if (instance != null) instance.removeModifier(uuid(s, i, a.id()));
        }
        for (var e : set.effects) {
            var effect = ForgeRegistries.MOB_EFFECTS.getValue(e.id());
            var current = p.getEffect(effect);
            if (current == null || !current.isAmbient() || current.isInfiniteDuration() || current.getAmplifier() != e.amplifier() || current.getDuration() > EFFECT_TICKS) continue;   // not the suit's: the player's own
            var saved = current.save(new CompoundTag());
            p.removeEffect(effect);
            if (saved.contains("HiddenEffect", 10)) p.addEffect(MobEffectInstance.load(saved.getCompound("HiddenEffect")));   // the suit's effect went over a weaker potion of the player's: it comes back with the time it has left
        }
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());      // like Health Boost running out
    }
}
