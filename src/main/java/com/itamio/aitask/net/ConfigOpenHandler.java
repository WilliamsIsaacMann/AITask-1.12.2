package com.itamio.aitask.net;

import com.itamio.aitask.client.ClientGui;

import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Client side: opens the configuration GUI with the server's current values. */
public class ConfigOpenHandler implements IMessageHandler<ConfigOpenPacket, IMessage>
{
    @Override
    public IMessage onMessage(ConfigOpenPacket message, MessageContext ctx)
    {
        ClientGui.openConfig(message);
        return null;
    }
}
