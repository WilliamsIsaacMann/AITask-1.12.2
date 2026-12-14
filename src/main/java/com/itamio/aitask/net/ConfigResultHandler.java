package com.itamio.aitask.net;

import com.itamio.aitask.client.GuiAITaskConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Client side: forwards save / test results into the open configuration GUI's status line. */
public class ConfigResultHandler implements IMessageHandler<ConfigResultPacket, IMessage>
{
    @Override
    public IMessage onMessage(ConfigResultPacket message, MessageContext ctx)
    {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            GuiScreen screen = Minecraft.getMinecraft().currentScreen;
            if (screen instanceof GuiAITaskConfig)
            {
                ((GuiAITaskConfig) screen).onServerResult(message.ok, message.message);
            }
        });
        return null;
    }
}
