package com.bluelotuscoding.eidolonunchained.kubejs;

import com.bluelotuscoding.eidolonunchained.api.DialogueBuilder;
import com.bluelotuscoding.eidolonunchained.api.Ids;
import com.bluelotuscoding.eidolonunchained.dialogue.Dialogue;
import dev.latvian.mods.kubejs.server.ServerEventJS;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.server.MinecraftServer;

/** {@code EidolonUnchainedEvents.dialogue(e => e.god(id)…)}: fired at server start and after every /reload (Wave C). */
public class DialogueEventJS extends ServerEventJS {
    public DialogueEventJS(MinecraftServer server) {
        super(server);
    }

    @Info("A god's dialogue: .listen .fallback .goodbye .talkTimeout .speechCooldown, .prayer(kind) and .topic(words...)")
    public DialogueBuilder god(String deityId) {
        return Dialogue.god(Ids.of(deityId, "deity"));
    }

    @Info("A fate, the gods' task (Wave D): .god .text .objective(EidolonUnchained.tasks…) .fulfilled .onComplete .then .once/.repeatable. Given with EidolonUnchained.giveFate(player, id)")
    public com.bluelotuscoding.eidolonunchained.task.Fate fate(String id) {
        return com.bluelotuscoding.eidolonunchained.task.Tasks.declare(new com.bluelotuscoding.eidolonunchained.task.Fate(Ids.of(id, "fate")));
    }
}
