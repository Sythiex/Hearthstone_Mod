package com.sythiex.hearthstonemod.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;

/**
 * Both loaders run the same batches against the same namespaced structure.
 */
public final class HearthstoneGameTests
{
    private static final String BATCH = "hearthstonemod";
    private static final List<EmbeddedChannel> channels = new ArrayList<>();

    @GameTestGenerator
    public List<TestFunction> tests()
    {
        boolean sable = GameTestPlatform.sableLoaded();
        if (!System.getProperty("hearthstonemod.restartTest", "").isEmpty())
        {
            if (!sable) throw new IllegalStateException("Restart verification requires -PsableCompat");
            return List.of(test("persistentDestinationAcrossServerRestart", SableRestartGameTests::persistentDestinationAcrossServerRestart));
        }

        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("legacyAndExternalLinksRoundTrip", HearthstoneDestinationGameTests::legacyAndExternalLinksRoundTrip));
        tests.add(test("missingProviderPreservesPlayerAndItem", HearthstoneDestinationGameTests::missingProviderPreservesPlayerAndItem));
        tests.add(test("pendingTimeoutAndCancellationReleaseLeases", HearthstoneDestinationGameTests::pendingTimeoutAndCancellationReleaseLeases));
        tests.add(test("simultaneousCastsOwnSeparateLeases", HearthstoneDestinationGameTests::simultaneousCastsOwnSeparateLeases));
        tests.add(test("castingStopsInSourceDimensionAndRetainsArrivalLease", HearthstoneDestinationGameTests::castingStopsInSourceDimensionAndRetainsArrivalLease));
        tests.add(test("crossDimensionDestinationIsPreparedBeforeMoving", HearthstoneDestinationGameTests::crossDimensionDestinationIsPreparedBeforeMoving));
        if (sable)
        {
            tests.add(test("movedBedAndBrokenBedUseCurrentTransform", SableDestinationGameTests::movedBedAndBrokenBedUseCurrentTransform));
            tests.add(test("legacyAndDeletedTargetsFailWithoutMutation", SableDestinationGameTests::legacyAndDeletedTargetsFailWithoutMutation));
            tests.add(test("copiedLinksRemainIndependentWhenRelinked", SableDestinationGameTests::copiedLinksRemainIndependentWhenRelinked));
            tests.add(test("heldUnloadedSublevelLoadsBeforeBedValidation", SableDestinationGameTests::heldUnloadedSublevelLoadsBeforeBedValidation, 150));
            tests.add(test("anchorChargeChangesOnlyAfterSuccessfulArrival", SableDestinationGameTests::anchorChargeChangesOnlyAfterSuccessfulArrival));
            tests.add(test("savedUnloadedSublevelResolvesFromDisk", SableDestinationGameTests::savedUnloadedSublevelResolvesFromDisk, 150));
            tests.add(test("obstructedBedUsesTransformedFallback", SableDestinationGameTests::obstructedBedUsesTransformedFallback));
            tests.add(test("concurrentResolutionsReleaseOnlyTheirOwnTickets", SableDestinationGameTests::concurrentResolutionsReleaseOnlyTheirOwnTickets));
            tests.add(test("plotIdentityMismatchIsRejected", SableDestinationGameTests::plotIdentityMismatchIsRejected));
        }
        return tests;
    }

    private static TestFunction test(String name, Scenario scenario)
    {
        return test(name, scenario, 100);
    }

    private static TestFunction test(String name, Scenario scenario, int timeout)
    {
        return new TestFunction(BATCH, name, "hearthstonemod_tests:empty", timeout, 0, true, helper ->
        {
            try
            {
                scenario.run(helper);
            } catch (IOException exception)
            {
                throw new UncheckedIOException(exception);
            }
        });
    }

    @FunctionalInterface
    private interface Scenario
    {
        void run(GameTestHelper helper) throws IOException;
    }

    static void track(EmbeddedChannel channel)
    {
        channels.add(channel);
    }

    @AfterBatch(batch = BATCH)
    public void closeChannels(ServerLevel level)
    {
        channels.forEach(EmbeddedChannel::finishAndReleaseAll);
        channels.clear();
    }
}
