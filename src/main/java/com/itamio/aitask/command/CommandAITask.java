package com.itamio.aitask.command;

import com.itamio.aitask.AITaskMod;
import com.itamio.aitask.ai.AiAgent;
import com.itamio.aitask.config.AITaskConfig;
import com.itamio.aitask.net.ConfigOpenPacket;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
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
        return "/aitask <goal> | /aitask configure | /aitask model [id] | /aitask endpoint [provider|url]";
    }

    @Override
    public int getRequiredPermissionLevel()
    {
        return AITaskConfig.commandPermissionLevel;
    }

    /** True when the player's client has this mod (unknown channels, e.g. singleplayer, count as yes). */
    private static boolean clientHasMod(EntityPlayerMP player)
    {
        try
        {
            net.minecraftforge.fml.common.network.handshake.NetworkDispatcher dispatcher =
                net.minecraftforge.fml.common.network.handshake.NetworkDispatcher.get(player.connection.netManager);
            if (dispatcher == null || dispatcher.getModList() == null)
            {
                return true;
            }
            return dispatcher.getModList().containsKey(com.itamio.aitask.Tags.MOD_ID);
        }
        catch (Throwable ignored)
        {
            return true;
        }
    }

    @Override
    public java.util.List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, BlockPos targetPos)
    {
        if (args.length == 1)
        {
            return getListOfStringsMatchingLastWord(args, "configure", "model", "endpoint");
        }
        if (args.length == 2 && "endpoint".equalsIgnoreCase(args[0]))
        {
            java.util.List<String> ids = new java.util.ArrayList<String>();
            for (com.itamio.aitask.ai.ProviderCatalog.Provider provider : com.itamio.aitask.ai.ProviderCatalog.all())
            {
                ids.add(provider.id);
            }
            return getListOfStringsMatchingLastWord(args, ids);
        }
        return java.util.Collections.emptyList();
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
        if ("configure".equals(first) || "config".equals(first) || "gui".equals(first))
        {
            EntityPlayerMP player = (EntityPlayerMP) sender;
            if (!clientHasMod(player))
            {
                throw new CommandException("The AI Task GUI needs the AI Task mod on your client. Edit config/aitask.cfg on the server instead.");
            }
            AITaskMod.NETWORK.sendTo(new ConfigOpenPacket(AITaskConfig.apiKey, AITaskConfig.provider,
                AITaskConfig.resolveBaseUrl(), AITaskConfig.resolveModel(), AITaskConfig.commandPermissionLevel), player);
            return;
        }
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
            else if (com.itamio.aitask.ai.ProviderCatalog.exists(value))
            {
                AITaskConfig.setProvider(value);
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
