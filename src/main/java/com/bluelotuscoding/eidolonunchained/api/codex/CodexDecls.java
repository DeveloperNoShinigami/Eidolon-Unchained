package com.bluelotuscoding.eidolonunchained.api.codex;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Codex declarations (decision D31). Startup scripts run on both sides and Eidolon's codex classes are client-only, so
 * builders record plain data here and the client turns it into Eidolon pages after {@code CodexEvents.PostInit}.
 */
public final class CodexDecls {
    /** One page: its kind and the arguments the kind needs (ids and lang keys as strings). */
    public static final class PageDecl {
        public final String kind;
        public final List<String> args;
        public Integer at;                          // explicit position in the chapter (0 = first); null = builder order
        public EntityOptions entity;                // kind "entity": how the model is shown (null = Eidolon's defaults)

        PageDecl(String kind, List<String> args) {
            this.kind = kind;
            this.args = args;
        }

        public String kind() { return kind; }
        public List<String> args() { return args; }
    }

    /**
     * {@code entityPage(id, {...})}. {@code scale} is the standard size (1 = fills the page's frame); {@code arrivalScale}
     * applies while the arrival clip plays, then eases back to {@code scale}. {@code text} adds a facing title page (the
     * entity's name over that text), as Eidolon's own bestiary pages do.
     */
    public record EntityOptions(double scale, Double arrivalScale, double rotate, String animation, String then,
                                boolean hideBelowGround, Double hideBehind, String text, boolean geckoOptions) {
        public static final EntityOptions DEFAULT = new EntityOptions(1, null, -30, null, null, false, null, null, false);
    }

    public static final class ChapterDecl {
        public final ResourceLocation id;
        public String titleKey;
        public ResourceLocation category;          // where its index entry goes (scripted or Eidolon category id)
        public ResourceLocation appendTo;          // an existing chapter to append the pages to instead
        public String icon;                        // item id for the index entry
        public Integer order;                      // position in the category index (0 = first); null = builder order
        public ResourceLocation before, after;     // or anchor next to another scripted chapter
        public final List<PageDecl> pages = new ArrayList<>();
        // the index entry stays hidden until the player meets all of these (Eidolon's locked index entries)
        public final List<ResourceLocation> requiredFacts = new ArrayList<>(), requiredResearch = new ArrayList<>(), requiredSigns = new ArrayList<>(),
                requiredDiscoveries = new ArrayList<>();
        public final List<ReputationRequirement> requiredReputation = new ArrayList<>();
        public final List<ResourceLocation> linkItems = new ArrayList<>();   // extra items that open this chapter from their tooltip

        public boolean locked() {
            return !requiredFacts.isEmpty() || !requiredResearch.isEmpty() || !requiredSigns.isEmpty() || !requiredDiscoveries.isEmpty() || !requiredReputation.isEmpty();
        }

        ChapterDecl(ResourceLocation id) {
            this.id = id;
            this.titleKey = id.getNamespace() + ".codex.chapter." + id.getPath();
        }
    }

    /**
     * A chapter's pages as the codex shows them: every chant page (the sign sequence and its text) whose spell has a castFx
     * is followed right after by its cast page ("fx", FxCodexPage). A .fxPage for a spell the chapter has a chant page for
     * moves there too; one for a spell without a chant page stays where it was declared.
     */
    public static List<PageDecl> withFxPages(ChapterDecl d) {
        var chanted = new java.util.HashSet<String>();
        for (var p : d.pages) if (p.kind.equals("chant") && p.args.size() > 1) chanted.add(String.valueOf(ResourceLocation.tryParse(p.args.get(1))));
        var shown = new java.util.HashSet<String>();
        var out = new ArrayList<PageDecl>();
        for (var p : d.pages) {
            if (p.kind.equals("fx") && p.args.size() > 1 && chanted.contains(String.valueOf(ResourceLocation.tryParse(p.args.get(1))))) continue;
            out.add(p);
            var spell = p.kind.equals("chant") && p.args.size() > 1 ? ResourceLocation.tryParse(p.args.get(1)) : null;
            if (spell != null && hasCastFx(spell) && shown.add(spell.toString())) {
                var fx = new PageDecl("fx", List.of("chant." + spell.getNamespace() + "." + spell.getPath(), spell.toString()));
                if (p.at != null) fx.at = p.at + 1;                 // placed pages insert in order: the chant at n, then this at n + 1
                out.add(fx);
            }
        }
        return out;
    }

    /** A cast page shows the chant's effect: a chant with no castFx (yet) gets none. */
    private static boolean hasCastFx(ResourceLocation spell) {
        return !com.bluelotuscoding.eidolonunchained.api.ScriptedSpell.castFx(elucent.eidolon.registries.Spells.find(spell)).isEmpty();
    }

    /** The chapter the codex adds in Eidolon's spells index for chants no chapter gives a cast page. */
    public static final ResourceLocation CHANT_CASTS = new ResourceLocation("eidolonunchained", "chant_casts");

    /**
     * Every chapter the codex builds: the scripted ones, then {@link #CHANT_CASTS} with a cast page ("fx") for each chant
     * players can learn ({@code ScriptedSpell.chants()}, not .testOnly()) that has a castFx and no scripted chapter pages,
     * so no chant with an effect is without one. Nothing is written per spell: the page plays the spell's own chant, animations and effect.
     */
    public static List<ChapterDecl> allChapters() {
        var out = new ArrayList<>(CHAPTERS.values());
        var paged = new java.util.HashSet<String>();
        for (var d : CHAPTERS.values())
            for (var p : withFxPages(d)) if (p.kind.equals("fx") && p.args.size() > 1) paged.add(String.valueOf(ResourceLocation.tryParse(p.args.get(1))));
        var auto = new ChapterDecl(CHANT_CASTS);
        auto.category = new ResourceLocation("eidolon", "spells");
        auto.icon = "eidolon:codex";
        for (var s : com.bluelotuscoding.eidolonunchained.api.ScriptedSpell.chants()) {
            var id = s.getRegistryName();
            if (hasCastFx(id) && paged.add(id.toString())) auto.pages.add(new PageDecl("fx", List.of("chant." + id.getNamespace() + "." + id.getPath(), id.toString())));
        }
        if (!auto.pages.isEmpty()) out.add(auto);
        return out;
    }

    /** {@code requiresReputation(deity, n)}: at least n reputation with the deity. */
    public record ReputationRequirement(ResourceLocation deity, int reputation) {
    }

    public static final class CategoryDecl {
        public final ResourceLocation id;
        public String nameKey;
        public String icon = "minecraft:book";
        public int color = 0xFFFFFFFF;
        public Integer order;                      // tab position (0 = first tab); null = after Eidolon's tabs, builder order
        public ResourceLocation before, after;     // or right next to another scripted tab
        public ResourceLocation book;              // a codex book this tab belongs to; null = the standard codex
        public final List<ResourceLocation> entries = new ArrayList<>();

        CategoryDecl(ResourceLocation id) {
            this.id = id;
            this.nameKey = id.getNamespace() + ".codex.category." + id.getPath();
        }
    }

    static final Map<ResourceLocation, ChapterDecl> CHAPTERS = new LinkedHashMap<>();
    static final Map<ResourceLocation, CategoryDecl> CATEGORIES = new LinkedHashMap<>();
    /** Signs some script placed on a sign-index page (so the fallback skips them). */
    static final Set<ResourceLocation> PLACED_SIGNS = new LinkedHashSet<>();
    static final Set<ResourceLocation> HIDDEN_SIGNS = new LinkedHashSet<>();

    private CodexDecls() {
    }

    public static Map<ResourceLocation, ChapterDecl> chapters() {
        return CHAPTERS;
    }

    public static Map<ResourceLocation, CategoryDecl> categories() {
        return CATEGORIES;
    }

    public static boolean isPlaced(ResourceLocation sign) {
        return PLACED_SIGNS.contains(sign);
    }

    public static boolean isHidden(ResourceLocation sign) {
        return HIDDEN_SIGNS.contains(sign);
    }

    public static void hideSign(ResourceLocation sign) {
        HIDDEN_SIGNS.add(sign);
    }
}
