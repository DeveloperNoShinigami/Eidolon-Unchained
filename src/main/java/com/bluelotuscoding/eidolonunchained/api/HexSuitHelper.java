package com.bluelotuscoding.eidolonunchained.api;

import com.bluelotuscoding.eidolonunchained.hexsuit.HexSuits;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/** {@code EidolonUnchained.hexSuit(player)}: what hex suit a player wears and what it does right now. */
public final class HexSuitHelper {
    private final Player player;

    HexSuitHelper(Player player) {
        this.player = player;
    }

    @Info("The id of the suit whose four pieces the player wears, or null")
    public @Nullable String suit() {
        var s = HexSuits.worn(player);
        return s == null ? null : s.id.toString();
    }

    @Info("The full set is worn: the crest gem glows")
    public boolean crestLit() {
        return HexSuits.crestLit(player);
    }

    @Info("The full set is worn and its focus is held or equipped: the focus's effects and attributes apply")
    public boolean bonusActive() {
        return HexSuits.bonusActive(player);
    }

    @Info("The full set is worn and the awakening trigger holds: the wearer is the god's spirit form")
    public boolean spiritForm() {
        return HexSuits.spiritForm(player);
    }
}
