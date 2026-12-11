package com.sythiex.hearthstonemod.fabric;

import java.util.LinkedHashSet;
import java.util.Set;

import com.sythiex.hearthstonemod.HearthstoneConstants;
import com.sythiex.hearthstonemod.network.HearthstoneNetworkBridge;
import com.sythiex.hearthstonemod.network.SyncHearthstoneCastingPayload;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Fabric networking registration and bridge creation for shared payloads.
 */
public final class HearthstoneFabricNetworking
{
    private HearthstoneFabricNetworking()
    {}

    /**
     * Checks the client's advertised protocol before registry and item synchronization.
     */
    public static void registerCommon()
    {
        PayloadTypeRegistry.configurationS2C().register(ProtocolMarker.TYPE, StreamCodec.unit(new ProtocolMarker()));
        PayloadTypeRegistry.playS2C().register(SyncHearthstoneCastingPayload.TYPE, SyncHearthstoneCastingPayload.STREAM_CODEC);

        String version = FabricLoader.getInstance().getModContainer(HearthstoneConstants.MOD_ID).orElseThrow().getMetadata().getVersion().getFriendlyString();
        ServerConfigurationConnectionEvents.BEFORE_CONFIGURE.register((handler, server) ->
        {
            if (!ServerConfigurationNetworking.canSend(handler, ProtocolMarker.TYPE))
            {
                handler.disconnect(Component.literal("Hearthstone Mod version mismatch: the server expects Hearthstone Mod " + version));
            }
        });
    }

    // The receiver's channel ID is the compatibility check. No marker packet needs to be sent.
    record ProtocolMarker() implements CustomPacketPayload
    {
        static final Type<ProtocolMarker> TYPE = new Type<>(HearthstoneConstants.id("protocol_v2"));

        @Override
        public Type<ProtocolMarker> type()
        {
            return TYPE;
        }
    }

    /**
     * Sends cast-state updates to the casting player and all tracking clients.
     */
    public static HearthstoneNetworkBridge createBridge()
    {
        return (player, casting) ->
        {
            SyncHearthstoneCastingPayload payload = new SyncHearthstoneCastingPayload(player.getId(), casting);
            Set<net.minecraft.server.level.ServerPlayer> recipients = new LinkedHashSet<>(PlayerLookup.tracking(player));
            recipients.add(player);
            recipients.forEach(serverPlayer -> ServerPlayNetworking.send(serverPlayer, payload));
        };
    }
}
