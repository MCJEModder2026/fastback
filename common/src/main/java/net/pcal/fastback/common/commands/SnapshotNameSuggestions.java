/*
 * FastBack - Fast, incremental Minecraft backups powered by Git.
 * Copyright (C) 2022 pcal.net
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation; either version 2
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; If not, see <http://www.gnu.org/licenses/>.
 */
package net.pcal.fastback.common.commands;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.pcal.fastback.common.logging.UserLogger;
import net.pcal.fastback.common.repo.Repo;
import net.pcal.fastback.common.repo.SnapshotId;

import java.util.Iterator;
import java.util.concurrent.CompletableFuture;

import static net.pcal.fastback.common.commands.Commands.gitOp;
import static net.pcal.fastback.common.utils.Executor.ExecutionLock.NONE;

abstract class SnapshotNameSuggestions implements ServerOnlyCustomSuggestion {

    static SnapshotNameSuggestions local() {
        return new SnapshotNameSuggestions() {
            @Override
            protected Iterator<SnapshotId> getSnapshotIds(Repo repo, UserLogger ulog) throws Exception {
                return repo.getLocalSnapshots().iterator();
            }
        };
    }

    static SnapshotNameSuggestions remote() {
        return new SnapshotNameSuggestions() {
            @Override
            protected Iterator<SnapshotId> getSnapshotIds(Repo repo, UserLogger ulog) throws Exception {
                return repo.getRemoteSnapshots().iterator();
            }
        };
    }

    @Override
    public CompletableFuture<Suggestions> generate(MinecraftServer server, CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        CompletableFuture<Suggestions> completableFuture = new CompletableFuture<>();
        try (final UserLogger ulog = UserLogger.ulog(commandSource(server, context.getSource()))) {
            gitOp(NONE, ulog, repo -> {
                final Iterator<SnapshotId> i = getSnapshotIds(repo, ulog);
                // Note to self: there's no point sorting here because the mc code (Suggestion.java) is
                // going to resort it anyway.
                while (i.hasNext()) builder.suggest(i.next().getShortName());
                completableFuture.complete(builder.buildFuture().get());
            });
        }
        return completableFuture;
    }

    /**
     * Adapt a suggestion context into something a {@link UserLogger} can send messages through.
     * During command *execution* the source is a full {@link CommandSourceStack}, but during
     * *suggestion* it is only a {@link SuggestionContext}. Rebuild a CommandSourceStack from the
     * server and the entity the suggestions were requested for (a {@link ServerPlayer} on the
     * server, if any), so FastBack's error/report messages still reach the right user.
     */
    private static CommandSourceStack commandSource(final MinecraftServer server, final SuggestionContext sc) {
        if (sc.entity() instanceof final ServerPlayer player) {
            return player.createCommandSourceStack();
        }
        final CommandSourceStack scs = server.createCommandSourceStack();
        if (scs != null) return scs;
        // No level loaded yet; build a source anyway so error reporting can't NPE.
        return new CommandSourceStack(
            CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, server.overworld(),
            LevelBasedPermissionSet.OWNER, MinecraftServer.SERVER_COMMAND_SENDER_NAME, server
        );
    }

    abstract protected Iterator<SnapshotId> getSnapshotIds(Repo repo, UserLogger log) throws Exception;

}
