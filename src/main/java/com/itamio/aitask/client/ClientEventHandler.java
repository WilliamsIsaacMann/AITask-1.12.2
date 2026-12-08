package com.itamio.aitask.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.input.Keyboard;

@SideOnly(Side.CLIENT)
public class ClientEventHandler
{
    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event)
    {
        GuiScreen gui = event.getGui();
        if (gui == null || gui instanceof GuiChatLong || gui.getClass() != GuiChat.class)
        {
            return;
        }
        String prefix = Keyboard.isKeyDown(Minecraft.getMinecraft().gameSettings.keyBindCommand.getKeyCode()) ? "/" : "";
        event.setGui(new GuiChatLong(prefix));
    }
}
