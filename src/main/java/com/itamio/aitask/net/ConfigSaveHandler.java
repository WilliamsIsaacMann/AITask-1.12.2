package com.itamio.aitask.net;

import com.itamio.aitask.config.AITaskConfig;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Server side: validates the sender's permission level, applies the edited
 * values to the config (persisted once), and answers with a result packet.
 * The API key is never written to the log.
 */
public class ConfigSaveHandler implements IMessageHandler<ConfigSavePacket, IMessage>
{
    @Override
    public IMessage onMessage(ConfigSavePacket message, MessageContext ctx)
    {
        EntityPlayerMP player = ctx.getServerHandler().player;
        player.getServer().addScheduledTask(() -> {
            if (!player.canUseCommand(AITaskConfig.commandPermissionLevel, "aitask"))
            {
                ConfigResultPacket reply = new ConfigResultPacket(false, "You lack permission to change the AI Task configuration.");
                com.itamio.aitask.AITaskMod.NETWORK.sendTo(reply, player);
                return;
            }
            AITaskConfig.applyEditable(message.apiKey, message.provider, message.baseUrl, message.model);
            String providerName = com.itamio.aitask.ai.ProviderCatalog.displayName(AITaskConfig.provider);
            ConfigResultPacket reply = new ConfigResultPacket(true,
                "Saved: " + providerName + " / " + (AITaskConfig.model.isEmpty() ? "(default model)" : AITaskConfig.model));
            com.itamio.aitask.AITaskMod.NETWORK.sendTo(reply, player);
        });
        return null;
    }
}
