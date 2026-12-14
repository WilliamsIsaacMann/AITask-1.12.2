package com.itamio.aitask.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Flat, dark button with an accent border on hover, used by the configuration screen. */
@SideOnly(Side.CLIENT)
public class FlatButton extends GuiButton
{
    private static final int BG = 0xFF232A36;
    private static final int BG_HOVER = 0xFF2E3748;
    private static final int BG_DISABLED = 0xFF1A1E25;
    private static final int BORDER = 0xFF3A4152;
    private static final int BORDER_HOVER = 0xFF7FB4FF;
    private static final int TEXT = 0xFFE6E9F0;

    public FlatButton(int id, int x, int y, int width, int height, String label)
    {
        super(id, x, y, width, height, label);
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks)
    {
        if (!this.visible)
        {
            return;
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        boolean hovered = mouseX >= this.x && mouseY >= this.y && mouseX < this.x + this.width && mouseY < this.y + this.height;
        int bg = !this.enabled ? BG_DISABLED : hovered ? BG_HOVER : BG;
        int border = this.enabled && hovered ? BORDER_HOVER : BORDER;
        Gui.drawRect(this.x, this.y, this.x + this.width, this.y + this.height, bg);
        Gui.drawRect(this.x, this.y, this.x + this.width, this.y + 1, border);
        Gui.drawRect(this.x, this.y + this.height - 1, this.x + this.width, this.y + this.height, border);
        Gui.drawRect(this.x, this.y, this.x + 1, this.y + this.height, border);
        Gui.drawRect(this.x + this.width - 1, this.y, this.x + this.width, this.y + this.height, border);
        int color = this.enabled ? TEXT : 0xFF5C6373;
        mc.fontRenderer.drawString(this.displayString, this.x + (this.width - mc.fontRenderer.getStringWidth(this.displayString)) / 2,
            this.y + (this.height - 8) / 2, color);
    }
}
