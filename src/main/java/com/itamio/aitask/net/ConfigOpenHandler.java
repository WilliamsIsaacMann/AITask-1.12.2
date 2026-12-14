package com.itamio.aitask.net;

import com.itamio.aitask.client.GuiAITaskConfig;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Client side: opens the configuration GUI with the server's current values. */
public class ConfigOpenHandler implements IMessageHandler<ConfigOpenPacket, IMessage>
{
    @Override
    public IMessage onMessage(ConfigOpenPacket message, MessageContext ctx)
    {
        Minecraft.getMinecraft().addScheduledTask(() -> Minecraft.getMinecraft().displayGuiScreen(
            new GuiAITaskConfig(message.apiKey, message.provider, message.baseUrl, message.model, message.permissionLevel)));
        return null;
    }
}
