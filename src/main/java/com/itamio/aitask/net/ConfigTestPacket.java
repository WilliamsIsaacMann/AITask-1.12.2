package com.itamio.aitask.net;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/**
 * Client -> server: asks the server to try a tiny AI request with the values
 * currently typed in the GUI (not yet saved) so the player can check a key.
 */
public class ConfigTestPacket implements IMessage
{
    public String apiKey;
    public String provider;
    public String baseUrl;
    public String model;

    public ConfigTestPacket()
    {
    }

    public ConfigTestPacket(String apiKey, String provider, String baseUrl, String model)
    {
        this.apiKey = apiKey;
        this.provider = provider;
        this.baseUrl = baseUrl;
        this.model = model;
    }

    @Override
    public void fromBytes(ByteBuf buf)
    {
        this.apiKey = ByteBufUtils.readUTF8String(buf);
        this.provider = ByteBufUtils.readUTF8String(buf);
        this.baseUrl = ByteBufUtils.readUTF8String(buf);
        this.model = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf)
    {
        ByteBufUtils.writeUTF8String(buf, this.apiKey == null ? "" : this.apiKey);
        ByteBufUtils.writeUTF8String(buf, this.provider == null ? "" : this.provider);
        ByteBufUtils.writeUTF8String(buf, this.baseUrl == null ? "" : this.baseUrl);
        ByteBufUtils.writeUTF8String(buf, this.model == null ? "" : this.model);
    }
}
