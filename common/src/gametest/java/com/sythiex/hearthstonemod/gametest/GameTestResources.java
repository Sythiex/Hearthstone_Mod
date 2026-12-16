package com.sythiex.hearthstonemod.gametest;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import com.sythiex.hearthstonemod.HearthstoneCasting;
import com.sythiex.hearthstonemod.compat.HearthstoneDestinationResolution;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestTimeoutException;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Resources owned by one scenario, including any ticks spent waiting for activation. */
final class GameTestResources implements AutoCloseable
{
    private final Deque<AutoCloseable> cleanup = new ArrayDeque<>();
    private BooleanSupplier activation;

    void onClose(AutoCloseable action)
    {
        cleanup.push(action);
    }

    void keepForRestart(GameTestResources seed)
    {
        cleanup.remove(seed);
    }

    void track(ServerPlayer player, EmbeddedChannel channel)
    {
        onClose(channel::finishAndReleaseAll);
        onClose(() ->
        {
            // Dimension travel can register a fake player in a level but not the server player list.
            ServerLevel level = player.serverLevel();
            if (level.players().contains(player))
            {
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                if (level.players().contains(player)) throw new IllegalStateException("Test player still registered after removal");
            }
        });
        onClose(() -> HearthstoneCasting.clear(player.getUUID()));
    }

    void await(HearthstoneDestinationResolution resolution, Predicate<HearthstoneDestinationResolution.Result> ready)
    {
        onClose(resolution);
        await(() -> ready.test(resolution.poll()));
    }

    void await(BooleanSupplier ready)
    {
        activation = ready;
    }

    boolean isWaiting()
    {
        return activation != null;
    }

    boolean poll(boolean deadline)
    {
        try
        {
            if (!activation.getAsBoolean())
            {
                if (deadline) throw new GameTestTimeoutException("Timed out waiting for the test condition");
                return false;
            }
        } catch (RuntimeException | Error failure)
        {
            // Preserve the assertion or timeout even if cleanup also fails.
            try (this) { throw failure; }
        }
        close();
        return true;
    }

    @Override
    public void close()
    {
        activation = null;
        // Pop before running so a second close is harmless, even after a cleanup failure.
        RuntimeException failure = null;
        while (!cleanup.isEmpty())
        {
            try
            {
                cleanup.pop().close();
            } catch (Exception exception)
            {
                if (failure == null) failure = new IllegalStateException("GameTest cleanup failed", exception);
                else failure.addSuppressed(exception);
            }
        }
        if (failure != null) throw failure;
    }
}
