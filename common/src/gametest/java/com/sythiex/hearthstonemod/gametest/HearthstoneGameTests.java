package com.sythiex.hearthstonemod.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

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
    private static final String CASTING_BATCH = "hearthstonemod_casting";
    private static final List<GameTestResources> active = new ArrayList<>();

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
        GameTestPlatform.addTests(tests);
        if (sable)
        {
            tests.add(test("movedBedAndBrokenBedUseCurrentTransform", SableDestinationGameTests::movedBedAndBrokenBedUseCurrentTransform));
            tests.add(test("legacyAndDeletedTargetsFailWithoutMutation", SableDestinationGameTests::legacyAndDeletedTargetsFailWithoutMutation));
            tests.add(test("repeatedLinksReusePoint", SableDestinationGameTests::repeatedLinksReusePoint));
            tests.add(test("copiedLinksRemainIndependentWhenRelinked", SableDestinationGameTests::copiedLinksRemainIndependentWhenRelinked));
            tests.add(test("heldUnloadedSublevelLoadsBeforeBedValidation", SableDestinationGameTests::heldUnloadedSublevelLoadsBeforeBedValidation, 150));
            tests.add(test("failedActivationReleasesResources", SableDestinationGameTests::failedActivationReleasesResources));
            tests.add(test("anchorChargeChangesOnlyAfterSuccessfulArrival", SableDestinationGameTests::anchorChargeChangesOnlyAfterSuccessfulArrival));
            tests.add(test("savedUnloadedSublevelResolvesFromDisk", SableDestinationGameTests::savedUnloadedSublevelResolvesFromDisk, 150));
            tests.add(test("obstructedBedUsesTransformedFallback", SableDestinationGameTests::obstructedBedUsesTransformedFallback));
            tests.add(test("concurrentResolutionsReleaseOnlyTheirOwnTickets", SableDestinationGameTests::concurrentResolutionsReleaseOnlyTheirOwnTickets));
            tests.add(test("plotIdentityMismatchIsRejected", SableDestinationGameTests::plotIdentityMismatchIsRejected));
        }
        return tests;
    }

    static TestFunction test(String name, Scenario scenario)
    {
        return test(name, scenario, 100);
    }

    private static TestFunction test(String name, Scenario scenario, int timeout)
    {
        return test(BATCH, name, scenario, timeout);
    }

    // Keep live casts separate from scenarios that clear all casts or replace the server config.
    static TestFunction castingTest(String name, Scenario scenario)
    {
        return test(CASTING_BATCH, name, scenario, 20);
    }

    private static TestFunction test(String batch, String name, Scenario scenario, int timeout)
    {
        return new TestFunction(batch, name, "hearthstonemod_tests:empty", timeout, 0, true, helper ->
        {
            GameTestResources resources = new GameTestResources();
            active.add(resources);
            resources.onClose(() -> active.remove(resources));
            try
            {
                scenario.run(helper, resources);
                if (resources.isWaiting())
                {
                    // GameTest catches exceptions from scheduled tasks. Only pending polls should retry.
                    for (long tick = helper.getTick(); tick <= timeout; tick++)
                    {
                        helper.runAtTickTime(tick, () ->
                        {
                            if (resources.poll(helper.getTick() >= timeout)) helper.succeed();
                        });
                    }
                    return;
                }
            } catch (IOException exception)
            {
                try (resources) { throw new UncheckedIOException(exception); }
            } catch (RuntimeException | Error failure)
            {
                try (resources) { throw failure; }
            }
            resources.close();
            helper.succeed();
        });
    }

    @FunctionalInterface
    interface Scenario
    {
        void run(GameTestHelper helper, GameTestResources resources) throws IOException;
    }

    @AfterBatch(batch = CASTING_BATCH)
    public void closeCastingResources(ServerLevel level)
    {
        closeRemainingResources(level);
    }

    @AfterBatch(batch = BATCH)
    public void closeRemainingResources(ServerLevel level)
    {
        // A stopped batch may never run the remaining scheduled ticks.
        try (GameTestResources remaining = new GameTestResources())
        {
            active.forEach(remaining::onClose);
        }
    }
}
