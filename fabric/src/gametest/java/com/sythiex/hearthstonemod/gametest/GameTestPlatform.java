package com.sythiex.hearthstonemod.gametest;

import com.mojang.authlib.GameProfile;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

final class GameTestPlatform
{
    private GameTestPlatform()
    {}

    static boolean sableLoaded()
    {
        return FabricLoader.getInstance().isModLoaded("sable");
    }

    static ServerPlayer player(ServerLevel level, GameProfile profile)
    {
        return FakePlayer.get(level, profile);
    }
}
