package com.bluelotuscoding.eidolonunchained.book;

import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.generator.AssetJsonGenerator;
import dev.latvian.mods.kubejs.item.ItemBuilder;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * KubeJS item type {@code 'eidolonunchained:codex_book'}: a codex book item. Right click opens the book (its own id
 * unless {@code .book(id)} says otherwise); {@code .geoModel(...)} gives it an animated GeckoLib model.
 */
public class CodexBookItemBuilder extends ItemBuilder {
    public transient ResourceLocation book;
    public transient ResourceLocation geoModel;

    public CodexBookItemBuilder(ResourceLocation id) {
        super(id);
        book = id;
        maxStackSize = 1;
    }

    @Info("The codex book right click opens (default: this item's id)")
    public CodexBookItemBuilder book(String bookId) {
        book = Ids.of(bookId, "codex book");
        return this;
    }

    @Info("""
            GeckoLib look 'ns:name': the 3D model everywhere, GUI slots included (texture() is then only the break particle).
            Files: geo/item/name.geo.json, animations/item/name.animation.json (clips closed, open, opened, close; opened loops
            while this book's codex is on screen), textures/item/name_geo.png (+ name_geo_glowmask.png to glow),
            models/item/name_geo.json (display transforms)""")
    public CodexBookItemBuilder geoModel(String id) {
        geoModel = new ResourceLocation(id);
        return this;
    }

    @Override
    public void generateAssetJsons(AssetJsonGenerator generator) {
        if (geoModel == null || modelJson != null) {
            super.generateAssetJsons(generator);
            return;
        }
        var model = new JsonObject();
        model.addProperty("parent", CodexBookItem.displayModel(geoModel).toString());
        var particle = new JsonObject();
        particle.addProperty("particle", textureJson.has("layer0") ? textureJson.get("layer0").getAsString()
                : geoModel.getNamespace() + ":item/" + geoModel.getPath() + "_geo");
        model.add("textures", particle);
        generator.json(AssetJsonGenerator.asItemModelLocation(id), model);
    }

    @Override
    public Item createObject() {
        return new CodexBookItem(book, geoModel, createItemProperties());
    }
}
