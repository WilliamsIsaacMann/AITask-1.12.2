package com.itamio.aitask.net;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * Server -> client: opens the AI Task configuration GUI with the values
 * currently stored in the server config. The API key is sent because the GUI
 * must be able to show and edit it; it is never written to logs.
 */
public class ConfigOpenPacket implements IMessage
{
    public String apiKey;
    public String provider;
    public String baseUrl;
    public String model;
    public int permissionLevel;

    public ConfigOpenPacket()
    {
    }

    public ConfigOpenPacket(String apiKey, String provider, String baseUrl, String model, int permissionLevel)
    {
        this.apiKey = apiKey;
        this.provider = provider;
        this.baseUrl = baseUrl;
        this.model = model;
        this.permissionLevel = permissionLevel;
    }

    @Override
    public void fromBytes(ByteBuf buf)
    {
        this.apiKey = ByteBufUtils.readUTF8String(buf);
        this.provider = ByteBufUtils.readUTF8String(buf);
        this.baseUrl = ByteBufUtils.readUTF8String(buf);
        this.model = ByteBufUtils.readUTF8String(buf);
        this.permissionLevel = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf)
    {
        ByteBufUtils.writeUTF8String(buf, this.apiKey == null ? "" : this.apiKey);
        ByteBufUtils.writeUTF8String(buf, this.provider == null ? "" : this.provider);
        ByteBufUtils.writeUTF8String(buf, this.baseUrl == null ? "" : this.baseUrl);
        ByteBufUtils.writeUTF8String(buf, this.model == null ? "" : this.model);
        buf.writeInt(this.permissionLevel);
    }
}
