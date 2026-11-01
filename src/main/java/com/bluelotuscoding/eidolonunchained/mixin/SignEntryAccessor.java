package com.bluelotuscoding.eidolonunchained.mixin;

import elucent.eidolon.api.spells.Sign;
import elucent.eidolon.codex.SignIndexPage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A sign grid tile's sign (package-private), for the codex slot keys. */
@Mixin(value = SignIndexPage.SignEntry.class, remap = false)
public interface SignEntryAccessor {
    @Accessor("sign")
    Sign eu$sign();
}
