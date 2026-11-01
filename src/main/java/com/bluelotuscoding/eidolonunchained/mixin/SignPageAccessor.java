package com.bluelotuscoding.eidolonunchained.mixin;

import elucent.eidolon.api.spells.Sign;
import elucent.eidolon.codex.SignPage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A sign page's sign (package-private), for the codex slot keys. */
@Mixin(value = SignPage.class, remap = false)
public interface SignPageAccessor {
    @Accessor("sign")
    Sign eu$sign();
}
