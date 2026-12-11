package com.sythiex.hearthstonemod.fabric;

import com.sythiex.hearthstonemod.client.HearthstoneClientCasting;
import com.sythiex.hearthstonemod.network.SyncHearthstoneCastingPayload;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * Fabric client networking hookup for shared Hearthstone payloads.
 */
public final class HearthstoneFabricClientNetworking
{
    private HearthstoneFabricClientNetworking()
    {}

    /**
     * Advertises the supported protocol and registers the receiver for cast-state sync.
     */
    public static void register()
    {
        ClientConfigurationNetworking.registerGlobalReceiver(HearthstoneFabricNetworking.ProtocolMarker.TYPE, (payload, context) -> {});
        ClientPlayNetworking.registerGlobalReceiver(SyncHearthstoneCastingPayload.TYPE, (payload, context) -> HearthstoneClientCasting.handleSync(payload));
    }
}
