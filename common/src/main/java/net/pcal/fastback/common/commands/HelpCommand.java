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

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;

import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.MinecraftServer;
import net.pcal.fastback.common.logging.UserLogger;
import net.pcal.fastback.common.logging.UserMessage;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
import static net.pcal.fastback.common.commands.Commands.FAILURE;
import static net.pcal.fastback.common.commands.Commands.SUCCESS;
import static net.pcal.fastback.common.commands.Commands.subcommandPermission;
import static net.pcal.fastback.common.logging.UserLogger.ulog;
import static net.pcal.fastback.common.logging.UserMessage.UserMessageStyle.ERROR;
import static net.pcal.fastback.common.logging.UserMessage.styledLocalized;
import static net.pcal.fastback.common.mod.Mod.mod;
import static net.pcal.fastback.common.repo.RepoFactory.rf;

enum HelpCommand implements Command {

    INSTANCE;

    private static final String COMMAND_NAME = "help";
    private static final String ARGUMENT = "subcommand";

    @Override
    public void register(final LiteralArgumentBuilder<CommandSourceStack> argb, PermissionsFactory<CommandSourceStack> pf) {
        argb.then(
                literal(COMMAND_NAME).
                        requires(subcommandPermission(COMMAND_NAME, pf)).
                        executes(HelpCommand::generalHelp).
                        then(
                                argument(ARGUMENT, StringArgument.word()).
                                        suggests(SuggestionProviders.serverOnly(new HelpTopicSuggestions())).
                                        executes(this::subcommandHelp)
                        )
        );
    }

    private static class HelpTopicSuggestions implements ServerOnlyCustomSuggestion {

        HelpTopicSuggestions() {
        }

        @Override
        public CompletableFuture<Suggestions> generate(final MinecraftServer server,
                                                       final CommandContext<? extends SuggestionContext> cc,
                                                       final SuggestionsBuilder builder) {
            getSubcommandNames(cc).forEach(builder::suggest);
            return builder.buildFuture();
        }
    }

    static int generalHelp(final CommandContext<CommandSourceStack> cc) {
        try (final UserLogger ulog = ulog(cc)) {
            StringWriter subcommands = null;
            for (final String available : getSubcommandNames(cc)) {
                if (subcommands == null) {
                    subcommands = new StringWriter();
                } else {
                    subcommands.append(", ");
                }
                subcommands.append(available);
            }
            ulog.message(UserMessage.localized("fastback.help.subcommands", String.valueOf(subcommands)));
            if (!rf().isGitRepo(mod().getWorldDirectory())) {
                ulog.message(UserMessage.localized("fastback.help.suggest-init"));
            }
            return SUCCESS;
        }
    }

    private int subcommandHelp(final CommandContext<CommandSourceStack> cc) {
        try (final UserLogger ulog = ulog(cc)) {
            final String subcommand = cc.getLastChild().getArgument(ARGUMENT, String.class);
            for (String available : getSubcommandNames(cc)) {
                if (subcommand.equals(available)) {
                    final String prefix = "/backup " + subcommand + ": ";
                    ulog.message(UserMessage.localized("fastback.help.command." + subcommand, prefix));
                    return SUCCESS;
                }
            }
            ulog.message(styledLocalized("fastback.chat.invalid-input", ERROR, subcommand));
        }
        return FAILURE;
    }

    private static List<String> getSubcommandNames(final CommandContext<?> cc) {
        final List<String> out = new ArrayList<>();
        cc.getNodes().get(0).getNode().getChildren().forEach(node -> out.add(node.getName()));
        return out;
    }
}
