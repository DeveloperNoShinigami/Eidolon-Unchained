package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.DeityHooks;
import com.bluelotuscoding.eidolonunchained.avatar.Avatars;
import com.bluelotuscoding.eidolonunchained.network.AvatarCuePacket;
import elucent.eidolon.common.deity.Deities;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Consumer;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.rl;

/**
 * Clip cues for a god's avatar entity (the {@code .model(id)} entity type): which entities hear their god speak, the
 * manifest on a fresh spawn, and the packet. The clips themselves play on the client (not testable here).
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class AvatarGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation ELDRITCH = rl("eu_examples:eldritch_deity");
    private static final ResourceLocation ELDRITCH_AVATAR = rl("eu_examples:eldritch_avatar");
    private static final ResourceLocation LIGHT_AVATAR = rl("eu_examples:light_avatar");

    public AvatarGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("a", "avatar.cue_targets_and_packet", AvatarGameTests::targets));
        t.add(test("b", "avatar.manifest_on_spawn", AvatarGameTests::manifest));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String batch, String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_avatar_" + batch, EidolonUnchained.MOD_ID + "." + name, STRUCTURE, 100, 0, true, fn);
    }

    private static void targets(GameTestHelper h) {
        var p = player(h);
        try {
            var type = ForgeRegistries.ENTITY_TYPES.getValue(ELDRITCH_AVATAR);
            check(h, DeityHooks.isAvatar(ELDRITCH_AVATAR) && DeityHooks.isAvatar(LIGHT_AVATAR) && !DeityHooks.isAvatar(rl("minecraft:zombie")), "a deity's .model is its avatar entity type");
            check(h, Avatars.near(p, ELDRITCH).isEmpty(), "no avatar near yet");
            var avatar = h.spawn(type, new BlockPos(5, 2, 5));
            var near = Avatars.near(p, ELDRITCH);
            check(h, near.size() == 1 && near.get(0) == avatar, "the god's avatar near the player hears it");
            check(h, Avatars.near(p, Deities.LIGHT_DEITY.getId()).isEmpty(), "another god's avatar entity type is not this one's");
            check(h, Avatars.near(p, Deities.DARK_DEITY.getId()).isEmpty(), "a god without .model has no avatar");
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            AvatarCuePacket.encode(new AvatarCuePacket(avatar.getId(), "talk"), buf);
            var back = AvatarCuePacket.decode(buf);
            check(h, back.entityId() == avatar.getId() && back.clip().equals("talk"), "the cue packet round-trips");
            h.succeed();
        } finally {
            leave(p);
        }
    }

    private static void manifest(GameTestHelper h) {
        var avatar = h.spawn(ForgeRegistries.ENTITY_TYPES.getValue(ELDRITCH_AVATAR), new BlockPos(5, 2, 5));
        var other = h.spawn(net.minecraft.world.entity.EntityType.COW, new BlockPos(3, 2, 3));
        check(h, Avatars.isManifesting(avatar), "a freshly spawned avatar waits to manifest");
        check(h, !Avatars.isManifesting(other), "other entities do not");
        h.runAfterDelay(6, () -> {
            check(h, !Avatars.isManifesting(avatar), "the manifest cue went out");
            h.succeed();
        });
    }
}
