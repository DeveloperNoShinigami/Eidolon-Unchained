package com.bluelotuscoding.eidolonunchained.kubejs;

import com.bluelotuscoding.eidolonunchained.seer.SeerEntity;
import com.bluelotuscoding.eidolonunchained.seer.Seers;
import dev.latvian.mods.kubejs.player.PlayerEventJS;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * {@code prophecyAccepted / prophecyCompleted} (extra id = the prophecy) and {@code seerSensed} (extra id = the
 * discovery a player made within seer.detectRadius of him), all server side.
 */
public class SeerPlayerEventJS extends PlayerEventJS {
    private final ServerPlayer player;
    private final @Nullable SeerEntity seer;
    private final ResourceLocation id;

    public SeerPlayerEventJS(ServerPlayer player, @Nullable SeerEntity seer, ResourceLocation id) {
        this.player = player;
        this.seer = seer;
        this.id = id;
    }

    @Override
    public Player getEntity() {
        return player;
    }

    @Info("The prophecy (prophecyAccepted / prophecyCompleted) or the discovery (seerSensed)")
    public String getId() {
        return id.toString();
    }

    @Info("The Seer, when one is involved and loaded (always for seerSensed), else null")
    public @Nullable SeerEntity getSeer() {
        return seer;
    }

    @Info("He says these lines to the player (typed out with Eidolon's sign sound, kept in chat; lang keys or text, %s = the player)")
    public void say(String... lines) {
        Seers.speakAsSeer(player, seer, List.of(lines), false);
    }
}
