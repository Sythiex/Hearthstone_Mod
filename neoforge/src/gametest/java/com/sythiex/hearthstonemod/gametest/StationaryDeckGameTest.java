package com.sythiex.hearthstonemod.gametest;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.sythiex.hearthstonemod.HearthstoneCasting;
import com.sythiex.hearthstonemod.HearthstoneCommon;
import com.sythiex.hearthstonemod.config.HearthstoneConfigData;
import com.sythiex.hearthstonemod.content.HearthstoneHomeLink;
import com.sythiex.hearthstonemod.content.HearthstoneLinkType;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

final class StationaryDeckGameTest
{
    private static final int CHANNEL_TICKS = 2;

    static void run(GameTestHelper helper, GameTestResources resources) throws IOException
    {
        var config = HearthstoneCommon.configStore();
        var previous = config.get();
        resources.onClose(() -> config.save(previous));
        config.save(new HearthstoneConfigData(CHANNEL_TICKS, previous.cooldown(), true, true, false, List.of()));

        var level = helper.getLevel();
        BlockPos floor = helper.absolutePos(new BlockPos(2, 1, 2));
        // GameTests can spawn millions of blocks out. Keep the physics body's horizontal
        // center on whole blocks so rounding cannot shift the deck on its first step.
        var boards = List.of(floor, floor.east(), floor.south(), floor.east().south());
        for (var board : boards)
        {
            level.setBlock(board.below(), Blocks.ICE.defaultBlockState(), 2);
            level.setBlock(board, Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
        }
        var platform = (ServerSubLevel) SubLevelAssemblyHelper.assembleBlocks(level, floor, boards, BoundingBox3i.from(boards));
        resources.onClose(() -> SubLevelContainer.getContainer(level).removeSubLevel(platform, SubLevelRemovalReason.REMOVED));
        platform.updateLastPose();
        BlockPos deck = platform.getPlot().getCenterBlock().above();
        BlockPos anchor = helper.absolutePos(new BlockPos(1, 2, 5));
        level.setBlock(anchor, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 1), 2);
        var link = new HearthstoneHomeLink(anchor, level.dimension().location(), HearthstoneLinkType.RESPAWN_ANCHOR);
        var air = login(level, resources, "CastAir");
        var block = login(level, resources, "CastBlock");
        var players = List.of(air, block);
        for (var player : players)
        {
            BlockPos feet = player == air ? deck : deck.east();
            Vec3 start = platform.logicalPose().transformPosition(Vec3.atBottomCenterOf(feet));
            player.setPos(start);
            player.setOnGround(true);
            ((EntityMovementExtension) player).sable$setTrackingSubLevel(platform);
            var stack = HearthstoneDestinationGameTests.stone(player, link);
            // The embedded connection needs one warmup tick to acquire normal gravity.
            player.connection.tick();
            if (player == air) player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
            else player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atBottomCenterOf(feet), Direction.UP, feet.below(), false));
            helper.assertTrue(HearthstoneCasting.isCasting(player.getUUID()), "Cast must start");
            player.connection.tick();
            helper.assertTrue(player.position().distanceToSqr(start) < 1.0E-8, "Connection must restore the stationary position");
            helper.assertTrue(HearthstoneCasting.isCasting(player.getUUID()), "Temporary gravity step interrupted the cast");
        }

        // Let the registered server event advance both players, without directly ticking casts.
        long startTick = helper.getTick();
        resources.await(() ->
        {
            long elapsed = helper.getTick() - startTick;
            for (var player : players)
            {
                if (elapsed < CHANNEL_TICKS)
                {
                    helper.assertTrue(HearthstoneCasting.isCasting(player.getUUID()), "Cast ended early");
                    continue;
                }
                var data = HearthstoneDestinationGameTests.data(player.getMainHandItem());
                helper.assertTrue(!HearthstoneCasting.isCasting(player.getUUID()) && data.lastUsedGameTime() == level.getGameTime() - 1
                        && player.position().distanceToSqr(Vec3.atCenterOf(anchor)) < 9,
                        player.getScoreboardName() + " must arrive on tick two, got " + player.position() + " with " + data);
            }
            return elapsed >= CHANNEL_TICKS;
        });
    }

    private static ServerPlayer login(ServerLevel level, GameTestResources resources, String name)
    {
        var server = level.getServer();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        var player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        resources.onClose(channel::finishAndReleaseAll);
        NetworkRegistry.configureMockConnection(connection);
        var list = server.getPlayerList();
        resources.onClose(() ->
        {
            if (list.getPlayers().contains(player)) list.remove(player);
        });
        list.placeNewPlayer(connection, player, cookie);
        return player;
    }
}
