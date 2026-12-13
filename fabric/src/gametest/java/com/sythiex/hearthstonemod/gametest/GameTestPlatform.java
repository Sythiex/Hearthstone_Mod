package com.sythiex.hearthstonemod.gametest;

import java.util.List;

import com.mojang.authlib.GameProfile;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

final class GameTestPlatform
{
    private GameTestPlatform()
    {}

    static void addTests(List<TestFunction> tests)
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
