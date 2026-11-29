package com.bluelotuscoding.eidolonunchained.entity;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.seer.SeerEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** EU entity types: the generic scripted chant projectile (D39) and the Seer (Wave D). */
public final class EUEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, EidolonUnchained.MOD_ID);

    public static final RegistryObject<EntityType<ChantProjectileEntity>> CHANT_PROJECTILE = ENTITIES.register("chant_projectile",
            () -> EntityType.Builder.<ChantProjectileEntity>of(ChantProjectileEntity::new, MobCategory.MISC)
                    .sized(0.35f, 0.35f).clientTrackingRange(6).updateInterval(2).build("chant_projectile"));

    public static final RegistryObject<EntityType<SeerEntity>> SEER = ENTITIES.register("seer",
            () -> EntityType.Builder.<SeerEntity>of(SeerEntity::new, MobCategory.CREATURE)
                    .sized(0.75f, 2.5f).clientTrackingRange(10).build("seer"));

    private EUEntities() {
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(SEER.get(),
                Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.5).add(Attributes.FOLLOW_RANGE, 48).build()));
    }
}
