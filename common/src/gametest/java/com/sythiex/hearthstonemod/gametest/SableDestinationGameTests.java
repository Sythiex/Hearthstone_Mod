package com.sythiex.hearthstonemod.gametest;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.sythiex.hearthstonemod.HearthstoneCommon;
import com.sythiex.hearthstonemod.config.HearthstoneConfigData;
import com.sythiex.hearthstonemod.compat.HearthstoneDestinationBridge;
import com.sythiex.hearthstonemod.compat.HearthstoneDestinationResolution;
import com.sythiex.hearthstonemod.compat.HearthstoneDestinationResolution.Result;
import com.sythiex.hearthstonemod.compat.HearthstoneDestinationResolution.Status;
import com.sythiex.hearthstonemod.compat.HearthstoneExternalTarget;
import com.sythiex.hearthstonemod.content.HearthstoneDataComponents;
import com.sythiex.hearthstonemod.content.HearthstoneHomeLink;
import com.sythiex.hearthstonemod.content.HearthstoneItemData;
import com.sythiex.hearthstonemod.content.HearthstoneLinkType;
import com.sythiex.hearthstonemod.content.ItemHearthstone;
import com.sythiex.hearthstonemod.compat.sable.SableDestinationBridge;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunkMap;
import dev.ryanhcode.sable.sublevel.tracking_points.SubLevelTrackingPointSavedData;
import dev.ryanhcode.sable.sublevel.tracking_points.TrackingPoint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestTimeoutException;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.joml.Vector3d;

/**
 * Actual Sable fixtures: no fake sublevel, transform, storage, or loading implementation.
 */
public final class SableDestinationGameTests
{
    static void movedBedAndBrokenBedUseCurrentTransform(GameTestHelper helper, GameTestResources resources)
    {
        Fixture fixture = fixture(helper, resources);
        ServerPlayer player = HearthstoneDestinationGameTests.player(resources, helper.getLevel());
        BlockPos respawn = helper.absolutePos(new BlockPos(1, 1, 1));
        player.setRespawnPosition(helper.getLevel().dimension(), respawn, 0, true, false);
        ItemStack stack = HearthstoneDestinationGameTests.stone(player, fixture.link());
        fixture.subLevel().logicalPose().position().add(12, 6, 9);
        fixture.subLevel().logicalPose().orientation().rotationY(Math.PI / 2);
        try (HearthstoneDestinationResolution resolution = ItemHearthstone.prepareCast(player, stack))
        {
            Result result = resolution.poll();
            helper.assertTrue(result.status() == Status.READY, "Loaded destination must resolve");
            helper.assertTrue(ItemHearthstone.finishCast(player, stack, result.destination()), "Bed teleport must succeed");
            Vec3 localArrival = fixture.subLevel().logicalPose().transformPositionInverse(player.position());
            helper.assertTrue(localArrival.distanceToSqr(Vec3.atCenterOf(fixture.home())) < 16, "Arrival must be near the bed in sublevel space");
            helper.assertTrue(player.getRespawnPosition().equals(respawn), "Hearthstone must not alter respawn position");
        }
        helper.getLevel().setBlock(fixture.home(), Blocks.AIR.defaultBlockState(), 2);
        helper.getLevel().setBlock(fixture.home().east(), Blocks.AIR.defaultBlockState(), 2);
        stack.set(HearthstoneDataComponents.hearthstoneData(), HearthstoneItemData.DEFAULT.withHomeLink(fixture.link()));
        try (HearthstoneDestinationResolution resolution = ItemHearthstone.prepareCast(player, stack))
        {
            Result result = resolution.poll();
            helper.assertTrue(result.status() == Status.READY && ItemHearthstone.finishCast(player, stack, result.destination()), "Confirmed missing bed uses transformed fallback");
            Vec3 expected = fixture.subLevel().logicalPose().transformPosition(Vec3.atBottomCenterOf(fixture.home()).add(0, 1, 0));
            helper.assertTrue(player.position().distanceToSqr(expected) < 0.001, "Fallback must use world-space coordinates");
            helper.assertTrue(HearthstoneDestinationGameTests.data(stack).homeLink().isEmpty(), "Confirmed missing bed clears link");
        }
    }

    static void legacyAndDeletedTargetsFailWithoutMutation(GameTestHelper helper, GameTestResources resources)
    {
        Fixture fixture = fixture(helper, resources);
        ServerPlayer player = HearthstoneDestinationGameTests.player(resources, helper.getLevel());
        HearthstoneHomeLink legacy = new HearthstoneHomeLink(fixture.home(), fixture.link().dimensionId(), HearthstoneLinkType.BED);
        try (HearthstoneDestinationResolution resolution = HearthstoneCommon.destinationBridge().prepare(player, legacy))
        {
            helper.assertTrue(resolution.poll().status() == Status.UNAVAILABLE, "Legacy plot links must require explicit relinking even when loaded");
        }
        ItemStack stack = HearthstoneDestinationGameTests.stone(player, fixture.link());
        fixture.container().removeSubLevel(fixture.subLevel(), SubLevelRemovalReason.REMOVED);
        Vec3 before = player.position();
        HearthstoneDestinationGameTests.cast(player);
        helper.assertTrue(player.position().equals(before), "Deleted target must not teleport");
        helper.assertTrue(HearthstoneDestinationGameTests.data(stack).homeLink().orElseThrow().equals(fixture.link()), "Deleted target preserves link");
        helper.assertTrue(HearthstoneDestinationGameTests.data(stack).lastUsedGameTime() == -1, "Deleted target must not consume cooldown");
    }

    static int pointCount(ServerLevel level)
    {
        int count = 0;
        for (@SuppressWarnings("unused") var ignored : SubLevelTrackingPointSavedData.getOrLoad(level).getAllTrackingPoints()) count++;
        return count;
    }

    static HearthstoneHomeLink linkBed(GameTestHelper helper, ServerPlayer player, BlockPos bed)
    {
        player.setShiftKeyDown(true);
        player.setPose(Pose.CROUCHING);
        var hit = new BlockHitResult(Vec3.atCenterOf(bed), Direction.UP, bed, false);
        var stack = player.getMainHandItem();
        var result = stack.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        helper.assertTrue(result == InteractionResult.SUCCESS, "Crouching main-hand use must succeed");
        var home = HearthstoneDestinationGameTests.data(stack).homeLink();
        helper.assertTrue(home.isPresent(), "Bed use must set a home link on the held Hearthstone");
        var link = home.orElseThrow();
        helper.assertTrue(link.homePos().equals(bed) && link.externalTarget().isPresent(), "Must link to the clicked Sable bed");
        return link;
    }

    static void repeatedLinksReusePoint(GameTestHelper helper, GameTestResources resources)
    {
        Fixture fixture = fixture(helper, resources);
        ServerLevel level = helper.getLevel();
        int before = pointCount(level);
        var player = HearthstoneDestinationGameTests.player(resources, level);
        HearthstoneDestinationGameTests.unlinkedStone(player);
        fixture.subLevel().logicalPose().position().add(12, 6, 9);
        fixture.subLevel().logicalPose().orientation().rotationY(Math.PI / 2);
        // The first click must establish the link before the 50 repeat clicks.
        for (int i = 0; i <= 50; i++)
        {
            var link = linkBed(helper, player, fixture.home());
            if (!link.equals(fixture.link()))
            {
                var id = link.externalTarget().orElseThrow().trackingPointId();
                resources.onClose(() -> SubLevelTrackingPointSavedData.getOrLoad(level).removeTrackingPoint(id));
                helper.fail("Bed click " + (i + 1) + " must reuse the tracking ID after movement and rotation");
            }
        }
        int added = pointCount(level) - before;
        helper.assertTrue(added == 0, "Initial link and 50 repeat bed links added " + added + " tracking points");
    }

    static void copiedLinksRemainIndependentWhenRelinked(GameTestHelper helper, GameTestResources resources)
    {
        ServerLevel level = helper.getLevel();
        Fixture first = fixture(helper, resources);
        Fixture second = fixture(helper, resources);
        int before = pointCount(level);
        ServerPlayer player = HearthstoneDestinationGameTests.player(resources, level);
        ItemStack original = HearthstoneDestinationGameTests.stone(player, second.link());
        for (int i = 0; i < 10; i++)
        {
            helper.assertTrue(linkBed(helper, player, first.home()).equals(first.link()), "Must reuse the first bed's point");
            helper.assertTrue(linkBed(helper, player, second.home()).equals(second.link()), "Must reuse the second bed's point");
        }
        ItemStack copy = original.copy();
        linkBed(helper, player, first.home());
        helper.assertTrue(pointCount(level) == before, "Alternating between two beds must not add tracking points");
        assertDestination(helper, player, copy, second);
        assertDestination(helper, player, original, first);
    }

    private static void assertDestination(GameTestHelper helper, ServerPlayer player, ItemStack stack, Fixture fixture)
    {
        helper.assertTrue(HearthstoneDestinationGameTests.data(stack).homeLink().orElseThrow().equals(fixture.link()), "Each stack keeps its own link");
        try (var resolution = ItemHearthstone.prepareCast(player, stack))
        {
            var result = resolution.poll();
            helper.assertTrue(result.status() == Status.READY && result.destination().homePos().equals(fixture.home()),
                    "Each stack must resolve to its own bed after relinking");
        }
    }

    static void heldUnloadedSublevelLoadsBeforeBedValidation(GameTestHelper helper, GameTestResources resources)
    {
        Fixture fixture = fixture(helper, resources);
        fixture.subLevel().logicalPose().position().set(12000, 100, 12000);
        fixture.subLevel().forceUpdateGlobalBounds();
        SubLevelHoldingChunkMap holding = fixture.container().getHoldingChunkMap();
        holding.moveToUnloaded(fixture.subLevel(), new ChunkPos(750, 750));
        helper.assertTrue(fixture.container().getSubLevel(fixture.id()) == null, "Fixture must start unloaded");
        ServerPlayer player = HearthstoneDestinationGameTests.player(resources, helper.getLevel());
        ItemStack stack = HearthstoneDestinationGameTests.stone(player, fixture.link());
        Vec3 before = player.position();
        resources.await(ItemHearthstone.prepareCast(player, stack), result ->
        {
            helper.assertTrue(result.status() != Status.UNAVAILABLE, "Held sublevel must remain recoverable");
            helper.assertTrue(player.position().equals(before), "Preparation must leave the player at source");
            if (result.status() == Status.PENDING) return false;
            helper.assertTrue(ItemHearthstone.finishCast(player, stack, result.destination()), "Recovered bed teleport succeeds");
            helper.assertTrue(player.position().distanceToSqr(new Vec3(12000, 100, 12000)) < 100, "Must arrive at the sublevel, not its plot");
            helper.assertTrue(HearthstoneDestinationGameTests.data(stack).homeLink().isPresent(), "Unloaded bed must not be treated as missing");
            return true;
        });
    }

    static void failedActivationReleasesResources(GameTestHelper helper, GameTestResources resources)
    {
        Fixture fixture = fixture(helper, resources);
        var holding = fixture.container().getHoldingChunkMap();
        fixture.subLevel().logicalPose().position().set(18000, 100, 18000);
        fixture.subLevel().forceUpdateGlobalBounds();
        holding.moveToUnloaded(fixture.subLevel(), new ChunkPos(1125, 1125));
        var player = HearthstoneDestinationGameTests.player(resources, helper.getLevel());
        var resolution = HearthstoneCommon.destinationBridge().prepare(player, fixture.link());
        resources.onClose(() -> helper.assertTrue(resolution.poll().status() == Status.UNAVAILABLE,
                "Timed-out preparation must close before fixture removal"));
        // Exercise the same final poll as a timed-out scenario without waiting for chunk activation.
        resources.await(resolution, result -> result.status() != Status.PENDING);
        try
        {
            resources.poll(true);
            helper.fail("A held fixture should time out on its first poll");
        } catch (GameTestTimeoutException expected)
        {
            if (expected.getSuppressed().length != 0) throw expected;
        }
        helper.assertTrue(fixture.container().getSubLevel(fixture.id()) == null && holding.getHoldingSubLevel(fixture.id()) == null,
                "Aborted fixture must not remain loaded or held");
        UUID trackingId = fixture.link().externalTarget().orElseThrow().trackingPointId();
        helper.assertTrue(SubLevelTrackingPointSavedData.getOrLoad(helper.getLevel()).getTrackingPoint(trackingId) == null,
                "Aborted fixture must release its tracking point");
    }

    static void anchorChargeChangesOnlyAfterSuccessfulArrival(GameTestHelper helper, GameTestResources resources) throws IOException
    {
        Fixture fixture = fixture(helper, resources);
        ServerLevel level = helper.getLevel();
        ServerPlayer player = HearthstoneDestinationGameTests.player(resources, level);
        HearthstoneConfigData previous = HearthstoneCommon.config();
        resources.onClose(() -> HearthstoneCommon.configStore().save(previous));
        HearthstoneCommon.configStore().save(new HearthstoneConfigData(previous.channelTime(), previous.cooldown(), true, true, true, List.of()));
        level.setBlock(fixture.home(), Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 2), 2);
        HearthstoneHomeLink link = HearthstoneCommon.destinationBridge().capture(level, fixture.home(), HearthstoneLinkType.RESPAWN_ANCHOR).link();
        UUID reference = link.externalTarget().orElseThrow().trackingPointId();
        var points = SubLevelTrackingPointSavedData.getOrLoad(level);
        resources.onClose(() -> points.removeTrackingPoint(reference));
        ItemStack stack = HearthstoneDestinationGameTests.stone(player, link);
        try (HearthstoneDestinationResolution resolution = ItemHearthstone.prepareCast(player, stack))
        {
            helper.assertTrue(ItemHearthstone.finishCast(player, stack, resolution.poll().destination()), "Anchor arrival succeeds");
            helper.assertTrue(level.getBlockState(fixture.home()).getValue(RespawnAnchorBlock.CHARGE) == 1, "Successful arrival consumes exactly one charge");
        }
        TrackingPoint point = points.getTrackingPoint(reference);
        points.setTrackingPoint(reference, new TrackingPoint(true, UUID.randomUUID(), point.lastSavedSubLevelPointer(), point.point(), null));
        stack.set(HearthstoneDataComponents.hearthstoneData(), HearthstoneItemData.DEFAULT.withHomeLink(link));
        HearthstoneDestinationGameTests.cast(player);
        helper.assertTrue(level.getBlockState(fixture.home()).getValue(RespawnAnchorBlock.CHARGE) == 1, "Unresolved destination must not consume charge");
        helper.assertTrue(HearthstoneDestinationGameTests.data(stack).lastUsedGameTime() == -1, "Failed anchor cast has no cooldown");
    }

    static void savedUnloadedSublevelResolvesFromDisk(GameTestHelper helper, GameTestResources resources)
    {
        Fixture fixture = fixture(helper, resources);
        fixture.subLevel().logicalPose().position().set(14000, 100, 14000);
        fixture.subLevel().forceUpdateGlobalBounds();
        SubLevelHoldingChunkMap holding = fixture.container().getHoldingChunkMap();
        ChunkPos storageChunk = new ChunkPos(875, 875);
        holding.moveToUnloaded(fixture.subLevel(), storageChunk);
        holding.updateChunkStatus(storageChunk, false);
        holding.processChanges();
        holding.saveAll();
        helper.assertTrue(fixture.container().getSubLevel(fixture.id()) == null && holding.getHoldingSubLevel(fixture.id()) == null,
                "Fixture must have neither a loaded nor an in-memory held sublevel");
        UUID trackingId = fixture.link().externalTarget().orElseThrow().trackingPointId();
        TrackingPoint point = SubLevelTrackingPointSavedData.getOrLoad(helper.getLevel()).getTrackingPoint(trackingId);
        helper.assertTrue(point.lastSavedSubLevelPointer() != null, "Sable must have updated the saved tracking pointer");
        ServerLevel source = helper.getLevel().getServer().getLevel(Level.NETHER);
        ServerPlayer player = HearthstoneDestinationGameTests.player(resources, source);
        ItemStack stack = HearthstoneDestinationGameTests.stone(player, fixture.link());
        try (HearthstoneDestinationResolution resolution = ItemHearthstone.prepareCast(player, stack))
        {
            Result result = resolution.poll();
            helper.assertTrue(result.status() == Status.READY, "Saved destination must load through its persistent pointer");
            helper.assertTrue(player.serverLevel() == source, "Cross-dimension preparation must leave the player at source");
            helper.assertTrue(ItemHearthstone.finishCast(player, stack, result.destination()), "Saved destination teleport succeeds");
            helper.assertTrue(player.serverLevel() == helper.getLevel(), "Arrival must enter the sublevel's dimension");
            helper.assertTrue(player.position().distanceToSqr(new Vec3(14000, 100, 14000)) < 100, "Disk recovery must preserve the transform");
        }
    }

    static void obstructedBedUsesTransformedFallback(GameTestHelper helper, GameTestResources resources)
    {
        Fixture fixture = fixture(helper, resources);
        ServerPlayer player = HearthstoneDestinationGameTests.player(resources, helper.getLevel());
        ItemStack stack = HearthstoneDestinationGameTests.stone(player, fixture.link());
        for (BlockPos pos : BlockPos.betweenClosed(fixture.home().offset(-3, 0, -3), fixture.home().offset(3, 3, 3)))
        {
            if (!pos.equals(fixture.home()) && !pos.equals(fixture.home().east()))
                helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
        }
        helper.assertTrue(BedBlock.findStandUpPosition(EntityType.PLAYER, helper.getLevel(), fixture.home(), Direction.EAST, 0).isEmpty(),
                "Fixture must obstruct every stand-up position");
        fixture.subLevel().logicalPose().position().add(10, 5, 10);
        fixture.subLevel().logicalPose().orientation().rotationY(Math.PI / 2);
        try (HearthstoneDestinationResolution resolution = ItemHearthstone.prepareCast(player, stack))
        {
            Result result = resolution.poll();
            helper.assertTrue(result.status() == Status.READY && ItemHearthstone.finishCast(player, stack, result.destination()), "Blocked bed keeps existing fallback behavior");
            Vec3 expected = fixture.subLevel().logicalPose().transformPosition(Vec3.atBottomCenterOf(fixture.home()).add(0, 1, 0));
            helper.assertTrue(player.position().distanceToSqr(expected) < 0.001, "Blocked arrival must transform the fallback");
            helper.assertTrue(HearthstoneDestinationGameTests.data(stack).homeLink().isPresent(), "An obstructed bed is not a missing bed");
        }
    }

    static void concurrentResolutionsReleaseOnlyTheirOwnTickets(GameTestHelper helper, GameTestResources resources)
    {
        Fixture fixture = fixture(helper, resources);
        int initialTickets = ticketCount(fixture);
        try (HearthstoneDestinationResolution first = HearthstoneCommon.destinationBridge().prepare(HearthstoneDestinationGameTests.player(resources, helper.getLevel()), fixture.link());
             HearthstoneDestinationResolution second = HearthstoneCommon.destinationBridge().prepare(HearthstoneDestinationGameTests.player(resources, helper.getLevel()), fixture.link()))
        {
            helper.assertTrue(first.poll().status() == Status.READY && second.poll().status() == Status.READY, "Both players must resolve the shared destination");
            helper.assertTrue(ticketCount(fixture) == initialTickets + 2, "Each resolver owns a separate Sable ticket");
            first.close();
            first.close();
            helper.assertTrue(ticketCount(fixture) == initialTickets + 1, "Idempotent cleanup must preserve the other player's ticket");
            second.close();
            helper.assertTrue(ticketCount(fixture) == initialTickets, "All temporary Sable tickets must be removed");
        }
    }

    private static int ticketCount(Fixture fixture)
    {
        return fixture.container().collectForceLoadTickets().values().stream().mapToInt(tickets -> tickets.size()).sum();
    }

    static void plotIdentityMismatchIsRejected(GameTestHelper helper, GameTestResources resources)
    {
        Fixture fixture = fixture(helper, resources);
        UUID id = fixture.link().externalTarget().orElseThrow().trackingPointId();
        var data = SubLevelTrackingPointSavedData.getOrLoad(helper.getLevel());
        TrackingPoint point = data.getTrackingPoint(id);
        data.setTrackingPoint(id, new TrackingPoint(true, UUID.randomUUID(), point.lastSavedSubLevelPointer(), point.point(), point.globalPlaceholderPosition()));
        ServerPlayer player = HearthstoneDestinationGameTests.player(resources, helper.getLevel());
        try (HearthstoneDestinationResolution resolution = HearthstoneCommon.destinationBridge().prepare(player, fixture.link()))
        {
            helper.assertTrue(resolution.poll().status() == Status.UNAVAILABLE, "A different owner in the plot must never be accepted");
        }
        var foreign = data.getTrackingPoint(id);
        var legacy = data.generateTrackingPoint(Vec3.atCenterOf(fixture.home()), fixture.subLevel());
        resources.onClose(() -> data.removeTrackingPoint(legacy));
        var legacyLink = new HearthstoneHomeLink(fixture.home(), fixture.link().dimensionId(), HearthstoneLinkType.BED,
                Optional.of(new HearthstoneExternalTarget(SableDestinationBridge.PROVIDER_ID, legacy)));
        var copy = HearthstoneDestinationGameTests.stone(player, legacyLink).copy();
        var replacement = linkBed(helper, player, fixture.home());
        var replacementId = replacement.externalTarget().orElseThrow().trackingPointId();
        resources.onClose(() -> data.removeTrackingPoint(replacementId));
        helper.assertTrue(!replacementId.equals(id) && !replacementId.equals(legacy) && data.getTrackingPoint(id).equals(foreign),
                "Do not overwrite a reassigned point or adopt an unrelated point at the same coordinates");
        helper.assertTrue(linkBed(helper, player, fixture.home()).equals(replacement), "The replacement must also be reusable");
        var shifted = new TrackingPoint(true, fixture.id(), point.lastSavedSubLevelPointer(), new Vector3d(point.point()).add(1, 0, 0), null);
        data.setTrackingPoint(replacementId, shifted);
        var freshId = linkBed(helper, player, fixture.home()).externalTarget().orElseThrow().trackingPointId();
        resources.onClose(() -> data.removeTrackingPoint(freshId));
        helper.assertTrue(!freshId.equals(replacementId) && data.getTrackingPoint(replacementId).equals(shifted),
                "A point moved to a different block must be left alone");
        try (var resolution = ItemHearthstone.prepareCast(player, copy))
        {
            var result = resolution.poll();
            helper.assertTrue(result.status() == Status.READY && result.destination().homePos().equals(fixture.home()),
                    "A copy with a pre-upgrade random ID must still resolve after relinking");
        }
    }

    static Fixture fixture(GameTestHelper helper, GameTestResources resources)
    {
        helper.assertTrue(HearthstoneCommon.destinationBridge() instanceof SableDestinationBridge, "Sable bootstrap must install the adapter");
        ServerLevel level = helper.getLevel();
        BlockPos bed = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(bed.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(bed.east().below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(bed, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST).setValue(BedBlock.PART, BedPart.FOOT), 2);
        level.setBlock(bed.east(), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST).setValue(BedBlock.PART, BedPart.HEAD), 2);
        List<BlockPos> blocks = List.of(bed, bed.east(), bed.below(), bed.east().below());
        ServerSubLevel subLevel = (ServerSubLevel) SubLevelAssemblyHelper.assembleBlocks(level, bed, blocks, BoundingBox3i.from(blocks));
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        UUID id = subLevel.getUniqueId();
        resources.onClose(() -> removeLoaded(container, id));
        BlockPos home = subLevel.getPlot().getCenterBlock();
        HearthstoneDestinationBridge.Capture capture = HearthstoneCommon.destinationBridge().capture(level, home, HearthstoneLinkType.BED);
        helper.assertTrue(capture.link() != null && capture.link().externalTarget().isPresent(), "Capture must create a persistent external link");
        trackLink(resources, level, id, capture.link());
        return new Fixture(container, subLevel, id, home, capture.link());
    }

    private static void removeLoaded(ServerSubLevelContainer container, UUID id)
    {
        SubLevel current = container.getSubLevel(id);
        if (current != null) container.removeSubLevel(current, SubLevelRemovalReason.REMOVED);
    }

    static void trackLink(GameTestResources resources, ServerLevel level, UUID id, HearthstoneHomeLink link)
    {
        UUID trackingId = link.externalTarget().orElseThrow().trackingPointId();
        resources.onClose(() ->
        {
            var points = SubLevelTrackingPointSavedData.getOrLoad(level);
            var container = SubLevelContainer.getContainer(level);
            var holding = container.getHoldingChunkMap();
            TrackingPoint point = points.getTrackingPoint(trackingId);
            if (container.getSubLevel(id) == null && (holding.getHoldingSubLevel(id) != null || point != null && id.equals(point.subLevelID())))
            {
                // An interrupted activation may still be held at a different chunk from its first save.
                if (holding.getHoldingSubLevel(id) != null) holding.saveAll();
                point = points.getTrackingPoint(trackingId);
                if (container.getSubLevel(id) == null && point != null && id.equals(point.subLevelID()) && point.lastSavedSubLevelPointer() != null)
                {
                    if (Sable.HELPER.getContaining(level, link.homePos()) != null)
                        throw new IllegalStateException("Another structure owns the fixture plot. Preserve the test world for inspection.");
                    holding.snatchAndLoad(point.lastSavedSubLevelPointer(), id);
                }
                if (container.getSubLevel(id) == null)
                    throw new IllegalStateException("Unable to recover fixture " + id + ". Preserve the test world for inspection.");
            }
            removeLoaded(container, id);
            points.removeTrackingPoint(trackingId);
        });
    }

    record Fixture(ServerSubLevelContainer container, ServerSubLevel subLevel, UUID id, BlockPos home, HearthstoneHomeLink link) {}
}
