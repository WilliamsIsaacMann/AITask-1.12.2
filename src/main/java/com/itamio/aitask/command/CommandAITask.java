package com.itamio.aitask.command;

import com.itamio.aitask.ai.AiAgent;
import com.itamio.aitask.config.AITaskConfig;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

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
        return "/aitask <what you want the AI to do>";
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
        if (AiAgent.isRunning())
        {
            throw new CommandException("An AI task is already running.");
        }
        AiAgent.start(server, (EntityPlayerMP) sender, String.join(" ", args));
    }
}
