package com.bluelotuscoding.eidolonunchained.effigy;

import com.bluelotuscoding.eidolonunchained.api.Ids;
import dev.latvian.mods.kubejs.block.BlockBuilder;
import dev.latvian.mods.kubejs.client.ModelGenerator;
import dev.latvian.mods.kubejs.client.VariantBlockStateGenerator;
import dev.latvian.mods.kubejs.generator.AssetJsonGenerator;
import dev.latvian.mods.kubejs.registry.BuilderBase;
import dev.latvian.mods.kubejs.registry.RegistryInfo;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * KubeJS block type {@code 'eidolonunchained:effigy'}: a real Eidolon effigy. Prayer, sacrifice and prayer incense work
 * at it exactly as at Eidolon's own, and a block placed on an altar counts as the altar's icon. Everything a KubeJS
 * block takes works too ({@code lightLevel}, {@code hardness}, {@code box}, {@code texture}, {@code item}, tags...).
 */
public class EffigyBlockBuilder extends BlockBuilder {
    public transient ResourceLocation deity;
    public transient ResourceLocation geoModel;
    public transient ResourceLocation activateSound = new ResourceLocation("eidolon", "select_rune");

    public EffigyBlockBuilder(ResourceLocation id) {
        super(id);
        defaultCutout();            // an effigy is not a full block
        soundType = SoundType.STONE;
        hardness = 2.8f;            // the unholy effigy's strength
        resistance = 3f;
    }

    @Info("Only prayers to this god count here (others are refused with an action-bar line). Without it any god's prayers do, as at Eidolon's effigies")
    public EffigyBlockBuilder deity(String deityId) {
        deity = Ids.of(deityId, "deity");
        return this;
    }

    @Info("""
            GeckoLib look 'ns:name': the model is drawn by a block entity renderer (blockstate and block model are only the break particle).
            Files: geo/block/name.geo.json, animations/block/name.animation.json (clip animation.name.idle loops, if present),
            textures/block/name_geo.png (+ name_geo_glowmask.png to glow). The model faces north and turns with the block.
            The effigy is stone until the god is prayed to or speaks (clips dormant / idle / talk, name_geo_dormant.png, a 'halo' locator for the wisps); see examples/kubejs/startup_scripts/eu_examples/common/effigies.js
            The inventory icon is a flat item model: the item texture (default ns:item/name)""")
    public EffigyBlockBuilder geoModel(String id) {
        geoModel = Ids.of(id, "geo model");
        return this;
    }

    @Info("The sound played when the effigy wakes from stone ('ns:sound'; default eidolon:select_rune)")
    public EffigyBlockBuilder activateSound(String soundId) {
        activateSound = Ids.of(soundId, "activate sound");
        return this;
    }

    @Override
    public Block createObject() {
        return new ScriptedEffigyBlock(this);
    }

    @Override
    public void createAdditionalObjects() {
        super.createAdditionalObjects();
        RegistryInfo.BLOCK_ENTITY_TYPE.addBuilder(new TypeBuilder(id, this));
    }

    /** Registers the block's own tile type ({@link ScriptedEffigyTile}), under the block's id, once the blocks exist. */
    private static final class TypeBuilder extends BuilderBase<BlockEntityType<?>> {
        private final EffigyBlockBuilder block;

        TypeBuilder(ResourceLocation id, EffigyBlockBuilder block) {
            super(id);
            this.block = block;
        }

        @Override
        public RegistryInfo getRegistryType() {
            return RegistryInfo.BLOCK_ENTITY_TYPE;
        }

        @Override
        public BlockEntityType<?> createObject() {
            var effigy = (ScriptedEffigyBlock) block.get();
            var self = new BlockEntityType<?>[1];
            self[0] = BlockEntityType.Builder.of((pos, state) -> new ScriptedEffigyTile(self[0], pos, state), effigy).build(null);
            effigy.entityType = self[0];
            return self[0];
        }
    }

    // ---- assets ----

    @Override
    protected void generateBlockStateJson(VariantBlockStateGenerator bs) {
        var m = model.isEmpty() ? newID("block/", "").toString() : model;
        bs.variant("facing=north", v -> v.model(m));
        bs.variant("facing=east", v -> v.model(m).y(90));
        bs.variant("facing=south", v -> v.model(m).y(180));
        bs.variant("facing=west", v -> v.model(m).y(270));
    }

    /** With a GeckoLib look the block model only carries the break particle: the renderer draws the effigy. */
    @Override
    protected void generateBlockModelJsons(AssetJsonGenerator generator) {
        if (geoModel == null) {
            super.generateBlockModelJsons(generator);
            return;
        }
        generator.blockModel(id, mg -> mg.texture("particle", textures.get("particle").getAsString()));
    }

    @Override
    protected void generateItemModelJson(ModelGenerator m) {
        if (geoModel == null) {
            super.generateItemModelJson(m);
            return;
        }
        m.parent("minecraft:item/generated");
        m.texture("layer0", itemBuilder.textureJson.has("layer0") ? itemBuilder.textureJson.get("layer0").getAsString()
                : id.getNamespace() + ":item/" + id.getPath());
    }
}
