package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.api.condition.EventContext;
import com.bluelotuscoding.eidolonunchained.research.ScriptTask;
import elucent.eidolon.api.research.ResearchTask;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.util.List;

/** Test-only reflective window into the package-private parts of the research tasks (kind, label, icon, task set contents). */
final class ResearchProbe {
    private static final String PKG = "com.bluelotuscoding.eidolonunchained.research.";

    private ResearchProbe() {
    }

    private static Object field(Object o, String name) {
        try {
            var f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object call(Object o, String name, Class<?>[] types, Object... args) {
        try {
            Method m = o.getClass().getDeclaredMethod(name, types);
            m.setAccessible(true);
            return m.invoke(o, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static String kind(ScriptTask t) {
        return (String) field(t, "kind");
    }

    static int count(ScriptTask t) {
        return (int) field(t, "count");
    }

    static ItemStack icon(ScriptTask t) {
        return (ItemStack) call(t, "iconStack", new Class<?>[0]);
    }

    static Component label(ScriptTask t) {
        return (Component) call(t, "label", new Class<?>[0]);
    }

    static boolean accepts(ScriptTask t, EventContext ctx) {
        return (boolean) call(t, "accepts", new Class<?>[]{EventContext.class}, ctx);
    }

    private static List<String> kindsOf(Object set, String list) {
        return ((List<?>) field(set, list)).stream().map(t -> (String) field(t, "kind")).toList();
    }

    static List<String> kinds(ResearchTask set) {
        return kindsOf(set, "tasks");
    }

    static List<String> trackedKinds(ResearchTask set) {
        return kindsOf(set, "tracked");
    }

    static boolean isTaskSet(ResearchTask task) {
        return task.getClass().getName().equals(PKG + "TaskSet");
    }
}
