package com.bluelotuscoding.eidolonunchained.thrall;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.casting.CasterProfileResolver;
import com.bluelotuscoding.eidolonunchained.patron.Patrons;
import elucent.eidolon.util.EntityUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The thrall screen: how it opens (owner only: sneak + right-click the thrall, the client hotkey while looking at it, or
 * {@code EidolonUnchained.openThrallScreen(player, entity)}) and what the thrall's bag does when it dies. A plain right-click
 * does nothing new.
 */
@Mod.EventBusSubscriber(modid = EidolonUnchained.MOD_ID)
public final class ThrallScreens {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, EidolonUnchained.MOD_ID);
    public static final RegistryObject<MenuType<ThrallMenu>> MENU = MENUS.register("thrall", () -> IForgeMenuType.create(ThrallMenu::new));
    /** The farthest (squared) the owner may stand from the thrall to open its screen and keep it open. */
    private static final double REACH_SQR = 8 * 8;

    private ThrallScreens() {
    }

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }

    /** May this player open the thrall's screen: it is their own living thrall, within reach. */
    public static boolean canOpen(Player player, Entity entity) {
        return entity instanceof Mob mob && mob.isAlive() && mob.level() == player.level() && player.distanceToSqr(mob) <= REACH_SQR && EntityUtil.isEnthralledBy(mob, player);
    }

    /** Opens the screen for the owner of the thrall; false (nothing opens) when {@link #canOpen} says no. */
    public static boolean open(Player player, Entity entity) {
        if (!(player instanceof ServerPlayer sp) || !canOpen(sp, entity)) return false;
        var mob = (Mob) entity;
        var profile = CasterProfileResolver.resolve(mob);
        var info = new ThrallMenu.Info(mob.getId(), mob.getType().is(ThrallGear.HUMANOID_THRALLS), sp.getGameProfile().getName(), Patrons.patronOf(mob),
                profile == null ? java.util.List.of() : java.util.List.copyOf(profile.spells));
        NetworkHooks.openScreen(sp, new SimpleMenuProvider((id, inv, p) -> new ThrallMenu(id, inv, mob, info), mob.getDisplayName()), info::write);
        return true;
    }

    /** The hotkey: the client names the thrall it is looking at; the server checks it is the sender's own and in reach. */
    public static void openById(ServerPlayer player, int entityId) {
        open(player, player.level().getEntity(entityId));
    }

    /** Sneak + right-click on your own thrall. */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || !event.getEntity().isShiftKeyDown()) return;
        // the client saw PASS for the main hand and also sends the off hand: swallow it, so a lead or name tag is not used too
        if (event.getHand() == InteractionHand.MAIN_HAND ? !open(event.getEntity(), event.getTarget()) : !canOpen(event.getEntity(), event.getTarget())) return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    /** A thrall that converts (piglin in the overworld, drowned zombie, cured villager…) keeps its bag and its bond. */
    @SubscribeEvent
    public static void onConvert(net.minecraftforge.event.entity.living.LivingConversionEvent.Post event) {
        if (event.getEntity().level().isClientSide()) return;
        event.getOutcome().getPersistentData().merge(event.getEntity().getPersistentData().copy());
    }

    /** Everything in the bag drops with the thrall. */
    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        var mob = event.getEntity();
        if (mob.level().isClientSide()) return;
        for (var stack : ThrallBag.takeAll(mob)) event.getDrops().add(new ItemEntity(mob.level(), mob.getX(), mob.getY(), mob.getZ(), stack));
    }
}
