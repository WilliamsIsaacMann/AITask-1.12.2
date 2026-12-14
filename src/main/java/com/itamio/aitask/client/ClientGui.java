package com.itamio.aitask.client;

import com.itamio.aitask.net.ConfigOpenPacket;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Client-only bridge for network handlers: all references to client GUI
 * classes live here, so the handlers themselves stay loadable on a dedicated
 * server (where these classes are stripped).
 */
@SideOnly(Side.CLIENT)
public final class ClientGui
{
    private ClientGui()
    {
    }

    public static void openConfig(ConfigOpenPacket message)
    {
        Minecraft.getMinecraft().addScheduledTask(() -> Minecraft.getMinecraft().displayGuiScreen(
            new GuiAITaskConfig(message.apiKey, message.provider, message.baseUrl, message.model, message.permissionLevel)));
    }

    public static void showResult(boolean ok, String message)
    {
        Minecraft.getMinecraft().addScheduledTask(() -> {
            GuiScreen screen = Minecraft.getMinecraft().currentScreen;
            if (screen instanceof GuiAITaskConfig)
            {
                ((GuiAITaskConfig) screen).onServerResult(ok, message);
            }
        });
    }
}
