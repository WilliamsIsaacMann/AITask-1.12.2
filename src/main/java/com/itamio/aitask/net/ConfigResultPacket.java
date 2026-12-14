package com.itamio.aitask.net;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

/** Server -> client: the result of a save or key test, shown in the GUI status line. */
public class ConfigResultPacket implements IMessage
{
    public boolean ok;
    public String message;

    public ConfigResultPacket()
    {
    }

    public ConfigResultPacket(boolean ok, String message)
    {
        this.ok = ok;
        this.message = message;
    }

    @Override
    public void fromBytes(ByteBuf buf)
    {
        this.ok = buf.readBoolean();
        this.message = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf)
    {
        buf.writeBoolean(this.ok);
        ByteBufUtils.writeUTF8String(buf, this.message == null ? "" : this.message);
    }
}
