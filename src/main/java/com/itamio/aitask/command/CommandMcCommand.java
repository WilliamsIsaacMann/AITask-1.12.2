package com.itamio.aitask.command;

import com.itamio.aitask.config.AITaskConfig;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;

public class CommandMcCommand extends CommandBase
{
    @Override
    public String getName()
    {
        return "command";
    }

    @Override
    public String getUsage(ICommandSender sender)
    {
        return "/command <run|nbt|item|kit|inv> ...";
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
            throw new CommandException("Only players can use /command.");
        }
        if (args.length == 0)
        {
            throw new CommandException(this.getUsage(sender));
        }
        String result = CommandRunner.execute((EntityPlayerMP) sender, String.join(" ", args));
        sender.sendMessage(new TextComponentString(result));
    }
}
