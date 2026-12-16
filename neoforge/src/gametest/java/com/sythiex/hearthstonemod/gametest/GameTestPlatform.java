package com.sythiex.hearthstonemod.gametest;

import static com.sythiex.hearthstonemod.gametest.HearthstoneDestinationGameTests.cast;
import static com.sythiex.hearthstonemod.gametest.HearthstoneDestinationGameTests.data;
import static com.sythiex.hearthstonemod.gametest.HearthstoneDestinationGameTests.stone;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;
import com.sythiex.hearthstonemod.HearthstoneCasting;
import com.sythiex.hearthstonemod.HearthstoneCommon;
import com.sythiex.hearthstonemod.HearthstoneConstants;
import com.sythiex.hearthstonemod.compat.HearthstoneDestination;
import com.sythiex.hearthstonemod.config.HearthstoneConfigData;
import com.sythiex.hearthstonemod.content.HearthstoneHomeLink;
import com.sythiex.hearthstonemod.content.HearthstoneLinkType;
import com.sythiex.hearthstonemod.gametest.HearthstoneDestinationGameTests.ProbeResolution;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;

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

    static void addTests(List<TestFunction> tests)
    {
        tests.add(HearthstoneGameTests.test("vetoedTravelPreservesAnchor", GameTestPlatform::vetoedTravelPreservesAnchor));
        if (sableLoaded()) tests.add(HearthstoneGameTests.castingTest("stationaryDeckCasts", StationaryDeckGameTest::run));
    }

    private static void vetoedTravelPreservesAnchor(GameTestHelper helper, GameTestResources resources) throws IOException
    {
        var config = HearthstoneCommon.configStore();
        var previous = config.get();
        resources.onClose(() -> config.save(previous));
        config.save(new HearthstoneConfigData(previous.channelTime(), previous.cooldown(), true, true, true, List.of()));
        ServerLevel level = helper.getLevel();
        ServerLevel source = level.getServer().getLevel(Level.NETHER);
        ServerPlayer player = HearthstoneDestinationGameTests.player(resources, source);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(pos, Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 1), 2);
        var stack = stone(player, new HearthstoneHomeLink(pos, level.dimension().location(), HearthstoneLinkType.RESPAWN_ANCHOR));
        var before = data(stack);
        var start = player.position();

        var bridge = HearthstoneCommon.destinationBridge();
        var network = HearthstoneCommon.networkBridge();
        resources.onClose(() -> HearthstoneCommon.setDestinationBridge(bridge));
        resources.onClose(() -> HearthstoneCommon.bootstrap(config.path().getParent(), network));
        var lease = new ProbeResolution(HearthstoneDestination.ordinary(level, pos));
        HearthstoneCommon.setDestinationBridge(HearthstoneDestinationGameTests.probeBridge(lease));
        List<Boolean> updates = new ArrayList<>();
        HearthstoneCommon.bootstrap(config.path().getParent(), (caster, casting) ->
        {
            if (caster == player) updates.add(casting);
        });
        class TravelVeto implements Consumer<EntityTravelToDimensionEvent>
        {
            boolean enabled = true;
            int cancellations;

            public void accept(EntityTravelToDimensionEvent event)
            {
                if (enabled && event.getEntity() == player && event.getDimension().equals(level.dimension()))
                {
                    event.setCanceled(true);
                    cancellations++;
                }
            }
        }
        var veto = new TravelVeto();
        NeoForge.EVENT_BUS.addListener(EntityTravelToDimensionEvent.class, veto);
        resources.onClose(() -> NeoForge.EVENT_BUS.unregister(veto));
        cast(player);
        helper.assertTrue(veto.cancellations == 1 && player.serverLevel() == source && player.position().equals(start), "Veto must leave player in place");
        int charge = level.getBlockState(pos).getValue(RespawnAnchorBlock.CHARGE);
        helper.assertTrue(charge == 1 && before.equals(data(stack)), "Veto changed charge or item: charge=" + charge + ", " + data(stack));
        helper.assertTrue(updates.equals(List.of(true, false)) && !HearthstoneCasting.isCasting(player.getUUID()) && lease.closes == 1,
                "Veto must stop casting once and immediately release the destination");

        veto.enabled = false;
        HearthstoneCommon.setDestinationBridge(bridge);
        cast(player);
        helper.assertTrue(player.serverLevel() == level && level.getBlockState(pos).getValue(RespawnAnchorBlock.CHARGE) == 0,
                "Retry must arrive and consume the last charge");
        helper.assertTrue(data(stack).homeLink().isEmpty() && data(stack).lastUsedGameTime() == level.getGameTime(),
                "Successful depletion must clear the link and start cooldown");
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
