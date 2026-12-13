package com.sythiex.hearthstonemod.compat.sable;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.tracking_points.SubLevelTrackingPointSavedData;
import dev.ryanhcode.sable.sublevel.tracking_points.TrackingPoint;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/**
 * Isolates Sable's persistent tracking-point implementation from shared item code.
 */
final class SableTrackingPoints
{
    private SableTrackingPoints()
    {}

    static UUID capture(ServerLevel level, BlockPos pos, ServerSubLevel subLevel)
    {
        // Sable cannot attach a first serialization pointer to a tracking point
        // after its never-saved sublevel has already unloaded. Establish that pointer
        // while the structure is still loaded; later Sable saves maintain it.
        if (subLevel.getLastSerializationPointer() == null)
        {
            SubLevelContainer.getContainer(level).getHoldingChunkMap().saveAll();
            if (subLevel.getLastSerializationPointer() == null) return null;
        }

        // Only look up IDs in our own namespace. Sable's random IDs (including legacy
        // links) may belong to other users of the same block and should not be touched.
        var points = SubLevelTrackingPointSavedData.getOrLoad(level);
        UUID owner = subLevel.getUniqueId();
        Vec3 center = Vec3.atCenterOf(pos);
        String key = SableDestinationBridge.PROVIDER_ID + "/" + level.dimension().location() + "/" + owner + "/" + pos.asLong();
        for (int slot = 0; ; slot++)
        {
            UUID id = UUID.nameUUIDFromBytes((key + "/" + slot).getBytes(StandardCharsets.UTF_8));
            TrackingPoint point = points.getTrackingPoint(id);
            if (point == null)
            {
                points.setTrackingPoint(id, new TrackingPoint(true, owner, subLevel.getLastSerializationPointer(),
                        new Vector3d(center.x, center.y, center.z), null));
                return id;
            }
            if (point.inSubLevel() && owner.equals(point.subLevelID()) && point.lastSavedSubLevelPointer() != null
                    && point.point().equals(center.x, center.y, center.z)) return id;
            // Sable may have reassigned or detached the old point. Copies can still
            // reference it, so leave it in place and use the next stable ID.
        }
    }

    static TrackingPoint get(ServerLevel level, UUID id)
    {
        return SubLevelTrackingPointSavedData.getOrLoad(level).getTrackingPoint(id);
    }

    /**
     * Resolves without consuming the reference, which may be shared by copied items.
     */
    static SubLevelTrackingPointSavedData.TakenLoginPoint resolve(ServerLevel level, UUID id)
    {
        return SubLevelTrackingPointSavedData.getOrLoad(level).take(id, false);
    }
}
