package com.itamio.aitask.client;

import java.io.IOException;
import java.util.List;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.itamio.aitask.AITaskMod;
import com.itamio.aitask.ai.ProviderCatalog;
import com.itamio.aitask.ai.ProviderCatalog.Provider;
import com.itamio.aitask.net.ConfigSavePacket;
import com.itamio.aitask.net.ConfigTestPacket;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The AI Task configuration screen (/aitask configure). Hand-drawn panel with
 * a scrollable provider list, editable base URL / model fields and a masked API
 * key field with a show/hide eye. Save and Test are executed by the server,
 * which owns the config file; the status line shows the answer.
 */
@SideOnly(Side.CLIENT)
public class GuiAITaskConfig extends GuiScreen
{
    private static final int PANEL_BG = 0xE6101216;
    private static final int PANEL_BORDER = 0xFF3A4152;
    private static final int ACCENT = 0xFF7FB4FF;
    private static final int TEXT = 0xFFE6E9F0;
    private static final int MUTED = 0xFF8A93A6;
    private static final int OK = 0xFF7BD88F;
    private static final int FAIL = 0xFFFF7A7A;
    private static final int ROW_BG = 0xFF1B2029;
    private static final int ROW_HOVER = 0xFF232A36;
    private static final int ROW_SELECTED = 0xFF27405F;

    private static final int ROW_HEIGHT = 14;
    private static final int MAX_LIST_ROWS = 7;
    private static final int MIN_LIST_ROWS = 3;
    private static final int PREFERRED_PANEL_W = 330;

    private final String initialKey;
    private final String initialProvider;
    private final String initialBaseUrl;
    private final String initialModel;
    private final int permissionLevel;

    private List<Provider> providers;
    private int selectedIndex;
    private int listScroll;

    private GuiTextField baseUrlField;
    private GuiTextField modelField;
    private GuiTextField keyField;
    /** The actual key while the field only shows a masked echo. */
    private String realKey;
    private boolean keyVisible;
    /** Whether the key field accepts editing (only while the eye shows it). */
    private boolean keyEditable;

    private FlatButton saveButton;
    private FlatButton testButton;
    private FlatButton eyeButton;

    private String status = "";
    private boolean statusOk = true;
    private boolean testing;

    // Layout, recomputed in initGui for the current window size.
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int listX;
    private int listY;
    private int listRows;
    private int fieldX;
    private int fieldW;
    private int columnW;

    public GuiAITaskConfig(String apiKey, String provider, String baseUrl, String model, int permissionLevel)
    {
        this.initialKey = apiKey == null ? "" : apiKey;
        this.initialProvider = provider == null || provider.isEmpty() ? "opencode-go" : provider;
        this.initialBaseUrl = baseUrl == null ? "" : baseUrl;
        this.initialModel = model == null ? "" : model;
        this.permissionLevel = permissionLevel;
    }

    @Override
    public void initGui()
    {
        this.buttonList.clear();
        this.providers = ProviderCatalog.all();
        this.selectedIndex = 0;
        for (int i = 0; i < this.providers.size(); i++)
        {
            if (this.providers.get(i).id.equalsIgnoreCase(this.initialProvider))
            {
                this.selectedIndex = i;
                break;
            }
        }

        // Adaptive layout: fits the normal 427x240 GUI area and degrades on smaller windows.
        this.panelW = Math.min(PREFERRED_PANEL_W, this.width - 8);
        this.listRows = Math.max(MIN_LIST_ROWS, Math.min(MAX_LIST_ROWS, (this.height - 164) / ROW_HEIGHT));
        this.panelH = 156 + this.listRows * ROW_HEIGHT;
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = Math.max(2, (this.height - this.panelH) / 2);
        this.listX = this.panelX + 8;
        this.listY = this.panelY + 34;
        this.columnW = Math.min(118, this.panelW * 38 / 100);
        this.fieldX = this.listX + this.columnW + 8;
        this.fieldW = this.panelX + this.panelW - 8 - this.fieldX;

        this.listScroll = Math.max(0, Math.min(this.selectedIndex - this.listRows / 2, this.providers.size() - this.listRows));

        int fieldTop = this.listY + this.listRows * ROW_HEIGHT + 10;
        this.baseUrlField = new GuiTextField(0, this.fontRenderer, this.fieldX, fieldTop, this.fieldW, 14);
        this.baseUrlField.setMaxStringLength(512);
        this.baseUrlField.setText(this.initialBaseUrl);

        this.modelField = new GuiTextField(1, this.fontRenderer, this.fieldX, fieldTop + 24, this.fieldW, 14);
        this.modelField.setMaxStringLength(128);
        this.modelField.setText(this.initialModel);

        int keyY = fieldTop + 48;
        this.keyField = new GuiTextField(2, this.fontRenderer, this.fieldX, keyY, this.fieldW - 20, 14);
        this.keyField.setMaxStringLength(512);
        this.realKey = this.initialKey;
        this.keyField.setText(mask(this.realKey));
        this.keyField.setEnabled(false);
        this.keyEditable = false;

        int buttonY = fieldTop + 72;
        int buttonW = (this.panelW - 16 - 12) / 3;
        this.saveButton = this.addButton(new FlatButton(10, this.panelX + 8, buttonY, buttonW, 18, "Save"));
        this.testButton = this.addButton(new FlatButton(11, this.panelX + 10 + buttonW, buttonY, buttonW, 18, "Test"));
        this.addButton(new FlatButton(13, this.panelX + 12 + buttonW * 2, buttonY, buttonW, 18, "Done"));
        this.eyeButton = this.addButton(new FlatButton(12, this.fieldX + this.fieldW - 18, keyY, 18, 14, "\u25cf"));

        Keyboard.enableRepeatEvents(true);
        this.refreshButtonState();
    }

    @Override
    public void onGuiClosed()
    {
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }

    private Provider selected()
    {
        return this.providers.get(this.selectedIndex);
    }

    private void selectProvider(int index)
    {
        if (index < 0 || index >= this.providers.size())
        {
            return;
        }
        String oldUrl = selected().baseUrl == null ? "" : selected().baseUrl;
        String oldModel = selected().defaultModel == null ? "" : selected().defaultModel;
        this.selectedIndex = index;
        Provider provider = selected();
        // Only replace the fields when they still hold the previous preset (do not clobber what the user typed).
        if (this.baseUrlField.getText().trim().isEmpty() || this.baseUrlField.getText().equals(oldUrl))
        {
            this.baseUrlField.setText(provider.baseUrl == null ? "" : provider.baseUrl);
        }
        if (this.modelField.getText().trim().isEmpty() || this.modelField.getText().equals(oldModel))
        {
            this.modelField.setText(provider.defaultModel == null ? "" : provider.defaultModel);
        }
        this.refreshButtonState();
    }

    private void refreshButtonState()
    {
        boolean allowed = true;
        if (this.mc != null && this.mc.player != null)
        {
            allowed = this.mc.player.canUseCommand(this.permissionLevel, "aitask");
        }
        if (this.saveButton != null)
        {
            this.saveButton.enabled = allowed;
        }
        if (this.testButton != null)
        {
            this.testButton.enabled = allowed && !this.testing;
            this.testButton.displayString = this.testing ? "Testing..." : "Test";
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks)
    {
        this.drawDefaultBackground();
        Gui.drawRect(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH, PANEL_BG);
        Gui.drawRect(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + 1, PANEL_BORDER);
        Gui.drawRect(this.panelX, this.panelY + this.panelH - 1, this.panelX + this.panelW, this.panelY + this.panelH, PANEL_BORDER);
        Gui.drawRect(this.panelX, this.panelY, this.panelX + 1, this.panelY + this.panelH, PANEL_BORDER);
        Gui.drawRect(this.panelX + this.panelW - 1, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH, PANEL_BORDER);

        this.drawCenteredString(this.fontRenderer, "AI Task  \u2022  Configuration", this.width / 2, this.panelY + 8, ACCENT);
        this.fontRenderer.drawString("Provider", this.listX, this.panelY + 22, MUTED);

        boolean mouseInList = mouseX >= this.listX && mouseX < this.listX + this.columnW
            && mouseY >= this.listY && mouseY < this.listY + this.listRows * ROW_HEIGHT;
        for (int row = 0; row < this.listRows; row++)
        {
            int index = this.listScroll + row;
            if (index >= this.providers.size())
            {
                break;
            }
            Provider provider = this.providers.get(index);
            int rowY = this.listY + row * ROW_HEIGHT;
            boolean hovered = mouseInList && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT - 1;
            int bg = index == this.selectedIndex ? ROW_SELECTED : hovered ? ROW_HOVER : ROW_BG;
            Gui.drawRect(this.listX, rowY, this.listX + this.columnW, rowY + ROW_HEIGHT - 1, bg);
            this.fontRenderer.drawString(this.trim(provider.name, this.columnW - 6), this.listX + 3, rowY + 3,
                index == this.selectedIndex ? TEXT : MUTED);
        }
        if (this.providers.size() > this.listRows)
        {
            int trackX = this.listX + this.columnW - 2;
            int trackH = this.listRows * ROW_HEIGHT - 1;
            int thumbH = Math.max(8, trackH * this.listRows / this.providers.size());
            int maxScroll = this.providers.size() - this.listRows;
            int thumbY = this.listY + (maxScroll == 0 ? 0 : (trackH - thumbH) * this.listScroll / maxScroll);
            Gui.drawRect(trackX, this.listY, trackX + 1, this.listY + trackH, 0xFF1A1E25);
            Gui.drawRect(trackX, thumbY, trackX + 1, thumbY + thumbH, ACCENT);
        }

        this.fontRenderer.drawString("Base URL" + (ProviderCatalog.CUSTOM_ID.equals(selected().id) ? " (custom)" : ""),
            this.fieldX, this.baseUrlField.y - 9, MUTED);
        this.baseUrlField.drawTextBox();
        this.fontRenderer.drawString("Model", this.fieldX, this.modelField.y - 9, MUTED);
        this.modelField.drawTextBox();
        String keyHint = selected().getHint();
        String keyLabel = keyHint.isEmpty() ? "API key" : "API key  (" + keyHint + ")";
        this.fontRenderer.drawString(this.trim(keyLabel, this.fieldW), this.fieldX, this.keyField.y - 9, MUTED);
        this.keyField.drawTextBox();
        this.eyeButton.displayString = this.keyVisible ? "\u25c9" : "\u25cf";

        super.drawScreen(mouseX, mouseY, partialTicks);

        int statusY = this.panelY + this.panelH - 18;
        if (this.status.isEmpty())
        {
            this.drawCenteredString(this.fontRenderer, "Saved on this server: config/aitask.cfg", this.width / 2, statusY, MUTED);
        }
        else
        {
            this.drawCenteredString(this.fontRenderer, this.trim(this.status, this.panelW - 12), this.width / 2, statusY,
                this.statusOk ? OK : FAIL);
        }
    }

    private static String repeat(char value, int count)
    {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < count; i++)
        {
            out.append(value);
        }
        return out.toString();
    }

    private String trim(String value, int maxPixels)
    {
        if (value == null)
        {
            return "";
        }
        if (this.fontRenderer.getStringWidth(value) <= maxPixels)
        {
            return value;
        }
        StringBuilder out = new StringBuilder();
        for (char c : value.toCharArray())
        {
            if (this.fontRenderer.getStringWidth(out.toString() + c + "..") > maxPixels)
            {
                break;
            }
            out.append(c);
        }
        return out.append("..").toString();
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException
    {
        switch (button.id)
        {
            case 10:
                this.sendSave();
                break;
            case 11:
                this.sendTest();
                break;
            case 12:
                if (this.keyVisible)
                {
                    this.realKey = this.keyField.getText();
                    this.keyField.setText(mask(this.realKey));
                    this.keyField.setEnabled(false);
                    this.keyField.setFocused(false);
                    this.keyEditable = false;
                }
                else
                {
                    this.keyField.setText(this.realKey);
                    this.keyField.setEnabled(true);
                    this.keyField.setFocused(true);
                    this.keyEditable = true;
                }
                this.keyVisible = !this.keyVisible;
                break;
            case 13:
                this.mc.displayGuiScreen(null);
                break;
            default:
                break;
        }
    }

    private void sendSave()
    {
        this.status = "Saving...";
        this.statusOk = true;
        // Keep the preset URL out of the override so provider preset updates still apply.
        String presetUrl = selected().baseUrl == null ? "" : selected().baseUrl;
        String url = this.baseUrlField.getText().trim();
        if (url.equals(presetUrl))
        {
            url = "";
        }
        AITaskMod.NETWORK.sendToServer(new ConfigSavePacket(this.currentKey(), selected().id,
            url, this.modelField.getText()));
    }

    private void sendTest()
    {
        this.testing = true;
        this.status = "Testing connection...";
        this.statusOk = true;
        this.refreshButtonState();
        AITaskMod.NETWORK.sendToServer(new ConfigTestPacket(this.currentKey(), selected().id,
            this.baseUrlField.getText(), this.modelField.getText()));
    }

    private String currentKey()
    {
        return this.keyVisible ? this.keyField.getText() : this.realKey;
    }

    private static String mask(String value)
    {
        return repeat('\u2022', Math.min(32, value == null ? 0 : value.length()));
    }

    /** Called from the network thread's scheduled task when the server answers. */
    public void onServerResult(boolean ok, String message)
    {
        this.status = message == null ? "" : message;
        this.statusOk = ok;
        this.testing = false;
        this.refreshButtonState();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException
    {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (inside(this.baseUrlField, mouseX, mouseY))
        {
            this.baseUrlField.mouseClicked(mouseX, mouseY, mouseButton);
        }
        if (inside(this.modelField, mouseX, mouseY))
        {
            this.modelField.mouseClicked(mouseX, mouseY, mouseButton);
        }
        if (this.keyEditable && inside(this.keyField, mouseX, mouseY))
        {
            this.keyField.mouseClicked(mouseX, mouseY, mouseButton);
        }

        if (mouseX >= this.listX && mouseX < this.listX + this.columnW
            && mouseY >= this.listY && mouseY < this.listY + this.listRows * ROW_HEIGHT)
        {
            int row = (mouseY - this.listY) / ROW_HEIGHT;
            this.selectProvider(this.listScroll + row);
        }
    }

    private static boolean inside(GuiTextField field, int mouseX, int mouseY)
    {
        return mouseX >= field.x && mouseX < field.x + field.width
            && mouseY >= field.y && mouseY < field.y + field.height;
    }

    @Override
    public void handleMouseInput() throws IOException
    {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0)
        {
            this.listScroll = Math.max(0, Math.min(this.listScroll + (wheel > 0 ? -1 : 1),
                Math.max(0, this.providers.size() - this.listRows)));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException
    {
        if (keyCode == Keyboard.KEY_ESCAPE)
        {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (this.keyEditable && this.keyField.textboxKeyTyped(typedChar, keyCode))
        {
            return;
        }
        if (this.baseUrlField.textboxKeyTyped(typedChar, keyCode))
        {
            return;
        }
        if (this.modelField.textboxKeyTyped(typedChar, keyCode))
        {
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void updateScreen()
    {
        super.updateScreen();
        this.keyField.updateCursorCounter();
        this.baseUrlField.updateCursorCounter();
        this.modelField.updateCursorCounter();
    }

    @Override
    public boolean doesGuiPauseGame()
    {
        return false;
    }
}
