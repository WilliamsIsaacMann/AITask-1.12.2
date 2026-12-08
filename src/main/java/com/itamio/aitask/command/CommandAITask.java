package com.itamio.aitask.command;

import com.itamio.aitask.ai.AiAgent;
import com.itamio.aitask.config.AITaskConfig;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;

public class CommandAITask extends CommandBase
{
    @Override
    public String getName()
    {
        return "aitask";
    }

    @Override
    public String getUsage(ICommandSender sender)
    {
        return "/aitask <goal> | /aitask model [id] | /aitask endpoint [go|zen|url]";
    }

    @Override
    public int getRequiredPermissionLevel()
    {
        return AITaskConfig.commandPermissionLevel;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException
    {
        if (!(sender instanceof EntityPlayerMP))
        {
            throw new CommandException("Only players can use /aitask.");
        }
        if (args.length == 0)
        {
            throw new CommandException(this.getUsage(sender));
        }
        String first = args[0].toLowerCase();
        if ("model".equals(first))
        {
            if (args.length == 1)
            {
                sender.sendMessage(new TextComponentString("\u00a77Model: \u00a7f" + AITaskConfig.model));
                return;
            }
            AITaskConfig.setModel(args[1]);
            sender.sendMessage(new TextComponentString("\u00a7aModel set to \u00a7f" + args[1]));
            return;
        }
        if ("endpoint".equals(first))
        {
            if (args.length == 1)
            {
                sender.sendMessage(new TextComponentString("\u00a77Endpoint: \u00a7f" + AITaskConfig.resolveBaseUrl()));
                sender.sendMessage(new TextComponentString("\u00a77Provider: \u00a7f" + AITaskConfig.provider + "\u00a77, model: \u00a7f" + AITaskConfig.model));
                return;
            }
            String value = args[1];
            String lower = value.toLowerCase();
            if ("zen".equals(lower))
            {
                AITaskConfig.setProvider("zen");
            }
            else if ("go".equals(lower) || "opencode-go".equals(lower))
            {
                AITaskConfig.setProvider("opencode-go");
            }
            else
            {
                AITaskConfig.setProvider("custom");
                AITaskConfig.setBaseUrl(value);
            }
            sender.sendMessage(new TextComponentString("\u00a7aEndpoint set to \u00a7f" + AITaskConfig.resolveBaseUrl()));
            return;
        }
        if (AiAgent.isRunning())
        {
            throw new CommandException("An AI task is already running.");
        }
        AiAgent.start(server, (EntityPlayerMP) sender, String.join(" ", args));
    }
}
