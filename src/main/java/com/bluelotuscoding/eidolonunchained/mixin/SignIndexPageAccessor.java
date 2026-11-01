package com.bluelotuscoding.eidolonunchained.mixin;

import elucent.eidolon.codex.SignIndexPage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** A sign grid page's tiles (package-private), for the codex slot keys. */
@Mixin(value = SignIndexPage.class, remap = false)
public interface SignIndexPageAccessor {
    @Accessor("entries")
    List<SignIndexPage.SignEntry> eu$entries();
}
