package com.bluelotuscoding.eidolonunchained.gametest;

import com.bluelotuscoding.eidolonunchained.EidolonUnchained;
import com.bluelotuscoding.eidolonunchained.api.DeityHooks;
import com.bluelotuscoding.eidolonunchained.avatar.Avatars;
import com.bluelotuscoding.eidolonunchained.network.AvatarCuePacket;
import com.bluelotuscoding.eidolonunchained.patron.Callings;
import elucent.eidolon.common.deity.Deities;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.check;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.leave;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.player;
import static com.bluelotuscoding.eidolonunchained.gametest.EUGameTests.rl;

/**
 * Clip cues for a god's avatar entity (the {@code .model(id)} entity type): which entities hear their god speak, the
 * manifest on a fresh spawn (once), and the packet a tracking player gets. The clips themselves play on the client (not testable here).
 */
@GameTestHolder(EidolonUnchained.MOD_ID)
public final class AvatarGameTests {
    private static final String STRUCTURE = EidolonUnchained.MOD_ID + ":empty";
    private static final ResourceLocation ELDRITCH = rl("eu_examples:eldritch_deity");
    private static final ResourceLocation ELDRITCH_AVATAR = rl("eu_examples:eldritch_avatar");
    private static final ResourceLocation LIGHT_AVATAR = rl("eu_examples:light_avatar");
    private static final ResourceLocation EU_CHANNEL = new ResourceLocation(EidolonUnchained.MOD_ID, "main");
    private static final int AVATAR_CUE_ID = 9;     // AvatarCuePacket's discriminator in EUNetwork (the tenth message)

    public AvatarGameTests() {
    }

    @GameTestGenerator
    public Collection<TestFunction> tests() {
        var t = new ArrayList<TestFunction>();
        t.add(test("a", "avatar.cue_targets_and_packet", AvatarGameTests::targets));
        t.add(test("b", "avatar.manifest_on_spawn", AvatarGameTests::manifest));
        t.add(test("c", "avatar.talk_cue_reaches_tracking_player", AvatarGameTests::talkCue));
        t.add(test("d", "avatar.no_remanifest_when_flagged", AvatarGameTests::noRemanifest));
        t.add(test("e", "avatar.manifest_on_first_sight", AvatarGameTests::manifestOnFirstSight));
        return EUGameTests.only(t);
    }

    private static TestFunction test(String batch, String name, Consumer<GameTestHelper> fn) {
        return new TestFunction(EidolonUnchained.MOD_ID + "_avatar_" + batch, EidolonUnchained.MOD_ID + "." + name, STRUCTURE, 100, 0, true, fn);
    }

    /** The avatar cues the server sent the player since last asked (drains the connection). */
    private static List<AvatarCuePacket> cues(ServerPlayer p) {
        var out = new ArrayList<AvatarCuePacket>();
        for (Object m : EUGameTests.outbound(p)) {
            if (!(m instanceof ClientboundCustomPayloadPacket c) || !EU_CHANNEL.equals(c.getIdentifier())) continue;
            var buf = new FriendlyByteBuf(c.getData().copy());
            try {
                if (buf.readUnsignedByte() == AVATAR_CUE_ID) out.add(AvatarCuePacket.decode(buf));
            } finally {
                buf.release();
            }
        }
        return out;
    }

    private static void targets(GameTestHelper h) {
        var p = player(h);
        net.minecraft.world.entity.Entity avatar = null;
        try {
            var type = ForgeRegistries.ENTITY_TYPES.getValue(ELDRITCH_AVATAR);
            check(h, DeityHooks.isAvatar(ELDRITCH_AVATAR) && DeityHooks.isAvatar(LIGHT_AVATAR) && !DeityHooks.isAvatar(rl("minecraft:zombie")), "a deity's .model is its avatar entity type");
            check(h, Avatars.near(p, ELDRITCH).isEmpty(), "no avatar near yet");
            avatar = h.spawn(type, new BlockPos(5, 2, 5));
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
            if (avatar != null) avatar.discard();
            leave(p);
        }
    }

    private static void manifest(GameTestHelper h) {
        var p = player(h);
        var avatar = h.spawn(ForgeRegistries.ENTITY_TYPES.getValue(ELDRITCH_AVATAR), new BlockPos(5, 2, 5));
        var other = h.spawn(net.minecraft.world.entity.EntityType.COW, new BlockPos(3, 2, 3));
        h.runAfterDelay(6, () -> {
            try {
                check(h, !Avatars.isManifesting(avatar) && !Avatars.isManifesting(other), "no manifest is left waiting");
                check(h, avatar.getPersistentData().getBoolean(Avatars.MANIFESTED), "the avatar is marked once seen, so it never manifests twice");
                var sent = cues(p);
                var mine = sent.stream().filter(c -> c.entityId() == avatar.getId()).toList();
                check(h, mine.size() == 1 && mine.get(0).clip().equals("manifest"),
                        "the player who saw it got exactly one 'manifest' cue for the avatar, got " + sent);
                check(h, sent.stream().noneMatch(c -> c.entityId() == other.getId()), "other entities get none");
                h.succeed();
            } finally {
                avatar.discard();
                other.discard();
                leave(p);
            }
        });
    }

    /** An avatar nobody has seen yet manifests when first seen; a player who comes later gets nothing. */
    private static void manifestOnFirstSight(GameTestHelper h) {
        if (h.getLevel().players().stream().anyMatch(pl -> !pl.getGameProfile().getName().equals("eu-test"))) {
            EidolonUnchained.LOGGER.warn("avatar.manifest_on_first_sight skipped: a real player is in the level and would be the first to see the avatar");
            h.succeed();
            return;
        }
        var avatar = h.spawn(ForgeRegistries.ENTITY_TYPES.getValue(ELDRITCH_AVATAR), new BlockPos(5, 2, 5));
        var first = new ServerPlayer[1];
        var second = new ServerPlayer[1];
        try {
            h.runAfterDelay(3, () -> {
                try {
                    check(h, !avatar.getPersistentData().getBoolean(Avatars.MANIFESTED), "nobody has seen it yet: not marked");
                    first[0] = player(h);
                } catch (RuntimeException e) {
                    done(avatar, first, second);
                    throw e;
                }
                h.runAfterDelay(5, () -> {
                    try {
                        var mine = cues(first[0]).stream().filter(c -> c.entityId() == avatar.getId()).toList();
                        check(h, mine.size() == 1 && mine.get(0).clip().equals("manifest"), "the first to see it got the manifest, got " + mine);
                        check(h, avatar.getPersistentData().getBoolean(Avatars.MANIFESTED), "and it is marked");
                        second[0] = player(h);
                    } catch (RuntimeException e) {
                        done(avatar, first, second);
                        throw e;
                    }
                    h.runAfterDelay(5, () -> {
                        try {
                            check(h, cues(second[0]).stream().noneMatch(c -> c.entityId() == avatar.getId() && c.clip().equals("manifest")), "a later player gets no manifest");
                            h.succeed();
                        } finally {
                            done(avatar, first, second);
                        }
                    });
                });
            });
        } catch (RuntimeException e) {
            done(avatar, first, second);
            throw e;
        }
    }

    private static void done(net.minecraft.world.entity.Entity avatar, ServerPlayer[] first, ServerPlayer[] second) {
        avatar.discard();
        if (first[0] != null) leave(first[0]);
        if (second[0] != null) leave(second[0]);
    }
    private static void talkCue(GameTestHelper h) {
        var p = player(h);
        var avatar = h.spawn(ForgeRegistries.ENTITY_TYPES.getValue(ELDRITCH_AVATAR), new BlockPos(5, 2, 5));
        h.runAfterDelay(4, () -> {                                           // tracked by now, the manifest cue is out
            try {
                cues(p);
                Callings.speak(p, ELDRITCH, false, Map.of(), List.of(Component.literal("Kneel.")));
                var sent = cues(p);
                check(h, sent.stream().anyMatch(c -> c.entityId() == avatar.getId() && c.clip().equals("talk")),
                        "the god speaking sends the tracking player a 'talk' cue for its avatar, got " + sent);
                Callings.speak(p, ELDRITCH, false, Map.of(), List.of());      // a closing (empty) speech cues nothing
                check(h, cues(p).stream().noneMatch(c -> c.entityId() == avatar.getId()), "an empty speech sends no cue");
                h.succeed();
            } finally {
                avatar.discard();
                leave(p);
            }
        });
    }

    private static void noRemanifest(GameTestHelper h) {
        var p = player(h);
        var type = ForgeRegistries.ENTITY_TYPES.getValue(ELDRITCH_AVATAR);
        var flagged = type.create(h.getLevel());
        flagged.getPersistentData().putBoolean(Avatars.MANIFESTED, true);          // what a dimension change or an earlier sighting leaves
        flagged.setPos(h.absoluteVec(new Vec3(5, 2, 5)));
        h.getLevel().addFreshEntity(flagged);
        h.runAfterDelay(6, () -> {
            try {
                check(h, !Avatars.isManifesting(flagged), "a flagged avatar seen again does not manifest");
                check(h, cues(p).stream().noneMatch(c -> c.entityId() == flagged.getId()), "and no cue is sent");
                h.succeed();
            } finally {
                flagged.discard();
                leave(p);
            }
        });
    }
}