package com.bluelotuscoding.eidolonunchained.mixin;

import elucent.eidolon.codex.Chapter;
import elucent.eidolon.codex.CodexGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The codex's open chapter and page are package-private; the codex slot keys read them, codex books set them. */
@Mixin(value = CodexGui.class, remap = false)
public interface CodexGuiAccessor {
    @Accessor("currentChapter")
    Chapter eu$chapter();

    @Accessor("currentChapter")
    void eu$setChapter(Chapter chapter);

    @Accessor("currentPage")
    int eu$page();

    @Accessor("INSTANCE")
    static CodexGui eu$instance() {
        throw new AssertionError();
    }

    @Accessor("INSTANCE")
    static void eu$setInstance(CodexGui gui) {
        throw new AssertionError();
    }
}
