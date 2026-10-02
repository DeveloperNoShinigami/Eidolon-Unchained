package com.bluelotuscoding.eidolonunchained.client;

import elucent.eidolon.codex.CodexGui;
import elucent.eidolon.codex.Page;
import elucent.eidolon.codex.TextPage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;

/**
 * {@code .codePage(key)}: script code laid out as written. Eidolon's {@link TextPage} re-wraps text like prose, which runs
 * a snippet's calls together; this page draws the lang text verbatim on the same blank page: one line per {@code \n},
 * leading spaces kept as indentation, never wrapped. A line wider than the page is drawn scaled down to fit. Optional
 * heading as Eidolon's {@code TitlePage} draws its title.
 */
public class CodePage extends Page {
    /** Usable width, as Eidolon's TextPage wraps (x + 4, 120 px). */
    static final int WIDTH = 120;
    static final int LINE_HEIGHT = 10;
    /** Dark blue-grey ink, distinct from the codex's brown prose. */
    static final int INK = 0xFF2B3A55;
    static final int COMMENT_INK = 0xFF5E6B57;

    private final String titleKey;
    private final String textKey;

    public CodePage(String titleKey, String textKey) {
        super(TextPage.BACKGROUND);
        this.titleKey = titleKey;
        this.textKey = textKey;
    }

    @Override
    public void render(CodexGui gui, GuiGraphics g, ResourceLocation bg, int x, int y, int mouseX, int mouseY) {
        var font = Minecraft.getInstance().font;
        int top = y + 4;
        if (titleKey != null) {
            var title = I18n.get(titleKey);
            drawText(g, title, x + 64 - font.width(title) / 2, y + 15 - 9);
            top = y + 24;
        }
        // no String.format (I18n.get): code may contain '%'
        var text = Language.getInstance().getOrDefault(textKey).replace("\r", "").replace("\t", "  ");
        int maxLines = (y + 160 - 4 - top) / LINE_HEIGHT;
        var lines = text.split("\n", -1);
        for (int i = 0; i < lines.length && i < maxLines; i++) {
            var line = lines[i];
            if (line.isBlank()) continue;
            int color = line.stripLeading().startsWith("//") ? COMMENT_INK : INK;
            int w = font.width(line);
            int ly = top + i * LINE_HEIGHT;
            if (w <= WIDTH) {
                g.drawString(font, line, x + 4, ly, color, false);
            } else {
                float s = WIDTH / (float) w;
                var pose = g.pose();
                pose.pushPose();
                // keep the scaled line vertically centred on its row
                pose.translate(x + 4, ly + (font.lineHeight * (1 - s)) / 2f, 0);
                pose.scale(s, s, 1);
                g.drawString(font, line, 0, 0, color, false);
                pose.popPose();
            }
        }
    }
}
