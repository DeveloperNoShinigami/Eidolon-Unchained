package com.bluelotuscoding.eidolonunchained.mixin;

import elucent.eidolon.codex.Chapter;
import elucent.eidolon.codex.CodexGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The codex's open chapter and page are package-private; the codex slot keys read them. */
@Mixin(value = CodexGui.class, remap = false)
public interface CodexGuiAccessor {
    @Accessor("currentChapter")
    Chapter eu$chapter();

    @Accessor("currentPage")
    int eu$page();
}
