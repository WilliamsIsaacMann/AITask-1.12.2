package com.itamio.aitask.net;

import com.itamio.aitask.config.AITaskConfig;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Receives chat messages longer than the vanilla 100 character limit. Slash
 * prefixed text is executed as a command, everything else is broadcast as
 * normal chat.
 */
public class LongChatHandler implements IMessageHandler<LongChatPacket, IMessage>
{
    @Override
    public IMessage onMessage(LongChatPacket message, MessageContext ctx)
    {
        EntityPlayerMP player = ctx.getServerHandler().player;
        player.getServer().addScheduledTask(() -> handle(player, message.getText()));
        return null;
    }

    private static void handle(EntityPlayerMP player, String text)
    {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty())
        {
            return;
        }
        if (trimmed.length() > AITaskConfig.maxPromptLength)
        {
            player.sendMessage(new TextComponentString("\u00a7cMessage too long."));
            return;
        }
        if (trimmed.startsWith("/"))
        {
            player.getServer().getCommandManager().executeCommand(player, trimmed.substring(1));
        }
        else
        {
            player.getServer().sendMessage(new TextComponentString("<" + player.getName() + "> " + trimmed));
        }
    }
}
