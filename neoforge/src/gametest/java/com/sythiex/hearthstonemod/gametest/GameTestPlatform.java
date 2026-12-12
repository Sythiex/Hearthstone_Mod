package com.sythiex.hearthstonemod.gametest;

import com.mojang.authlib.GameProfile;
import com.sythiex.hearthstonemod.HearthstoneConstants;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

@EventBusSubscriber(modid = HearthstoneConstants.MOD_ID)
public final class GameTestPlatform
{
    private GameTestPlatform()
    {}

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event)
    {
        if (Boolean.getBoolean("hearthstonemod.gametest")) event.register(HearthstoneGameTests.class);
    }

    static boolean sableLoaded()
    {
        return ModList.get().isLoaded("sable");
    }

    static ServerPlayer player(ServerLevel level, GameProfile profile)
    {
        return new FakePlayer(level, profile);
    }
}
