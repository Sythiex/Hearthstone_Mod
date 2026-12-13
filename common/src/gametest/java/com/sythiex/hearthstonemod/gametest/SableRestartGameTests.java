package com.sythiex.hearthstonemod.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import com.sythiex.hearthstonemod.compat.HearthstoneDestinationResolution;
import com.sythiex.hearthstonemod.compat.HearthstoneDestinationResolution.Status;
import com.sythiex.hearthstonemod.content.HearthstoneHomeLink;
import com.sythiex.hearthstonemod.content.ItemHearthstone;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.tracking_points.SubLevelTrackingPointSavedData;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * Two-process test of independent, reusable destinations in separate saved plots.
 */
public final class SableRestartGameTests
{
    private static final List<Vec3> TARGETS = List.of(new Vec3(16000, 100, 16000), new Vec3(17600, 100, 16000));

    static void persistentDestinationAcrossServerRestart(GameTestHelper helper, GameTestResources resources) throws IOException
    {
        Path referenceFile = Path.of("hearthstone-restart.json");
        String stage = System.getProperty("hearthstonemod.restartTest");
        var level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        var player = HearthstoneDestinationGameTests.player(resources, level);
        if (stage.equals("seed"))
        {
            GameTestResources seed = new GameTestResources();
            resources.onClose(seed);
            int before = SableDestinationGameTests.pointCount(level);
            var holdingMap = container.getHoldingChunkMap();
            List<HearthstoneHomeLink> links = new ArrayList<>();
            // Unload each structure before reusing the assembly site. Overlapping
            // structures can become a single loading dependency chain in Sable.
            for (Vec3 target : TARGETS)
            {
                var fixture = SableDestinationGameTests.fixture(helper, seed);
                if (links.isEmpty()) HearthstoneDestinationGameTests.stone(player, fixture.link());
                var link = SableDestinationGameTests.linkBed(helper, player, fixture.home());
                helper.assertTrue(link.equals(fixture.link()), "Capture must reuse the bed's tracking ID");
                links.add(link);
                var subLevel = fixture.subLevel();
                subLevel.logicalPose().position().set(target.x, target.y, target.z);
                subLevel.forceUpdateGlobalBounds();
                holdingMap.moveToUnloaded(subLevel, new ChunkPos((int) target.x >> 4, (int) target.z >> 4));
            }
            holdingMap.saveAll();
            int count = SableDestinationGameTests.pointCount(level);
            helper.assertTrue(count == before + 2, "Two beds must add exactly two tracking points");
            var saved = new JsonObject();
            saved.addProperty("pointCount", count);
            saved.add("links", HearthstoneHomeLink.CODEC.listOf().encodeStart(JsonOps.INSTANCE, links).getOrThrow());
            Files.writeString(referenceFile, saved.toString());
            // The test server's normal shutdown saves tracking-point SavedData and occupancy.
            resources.keepForRestart(seed);
            return;
        }
        helper.assertTrue(stage.equals("verify"), "restartTest must be seed or verify");
        var saved = JsonParser.parseString(Files.readString(referenceFile)).getAsJsonObject();
        var links = HearthstoneHomeLink.CODEC.listOf().parse(JsonOps.INSTANCE, saved.get("links")).getOrThrow();
        helper.assertTrue(links.size() == TARGETS.size(), "Both bed links must survive restart");
        var points = SubLevelTrackingPointSavedData.getOrLoad(level);
        for (var link : links)
        {
            var point = points.getTrackingPoint(link.externalTarget().orElseThrow().trackingPointId());
            helper.assertTrue(point != null && point.subLevelID() != null && point.lastSavedSubLevelPointer() != null, "Tracking point must survive process restart");
            SableDestinationGameTests.trackLink(resources, level, point.subLevelID(), link);
            helper.assertTrue(container.getSubLevel(point.subLevelID()) == null, "Saved target must initially be unloaded in the restarted server");
        }
        int count = SableDestinationGameTests.pointCount(level);
        helper.assertTrue(count == saved.get("pointCount").getAsInt(), "Restart must preserve the tracking point count");
        for (int i = 0; i < links.size(); i++)
        {
            var link = links.get(i);
            var stack = HearthstoneDestinationGameTests.stone(player, link);
            try (HearthstoneDestinationResolution resolution = ItemHearthstone.prepareCast(player, stack))
            {
                var result = resolution.poll();
                helper.assertTrue(result.status() == Status.READY, "Persisted target must load after restart");
                helper.assertTrue(ItemHearthstone.finishCast(player, stack, result.destination()), "Teleport to restarted destination must succeed");
                helper.assertTrue(player.position().distanceToSqr(TARGETS.get(i)) < 100, "Arrival must use the saved world transform");
                helper.assertTrue(HearthstoneDestinationGameTests.data(stack).homeLink().orElseThrow().equals(link), "Restarted bed link must remain intact");
            }
        }
        for (var link : links)
            helper.assertTrue(SableDestinationGameTests.linkBed(helper, player, link.homePos()).equals(link), "Relinking must reuse the saved point");
        helper.assertTrue(SableDestinationGameTests.pointCount(level) == count, "Relinking after restart must add no points");
        LogUtils.getLogger().info("Verified {} tracking points before restart, after restart and after relinking", count);
    }
}
