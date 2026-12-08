package com.itamio.aitask.util;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.command.CommandResultStats;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

/**
 * Command sender for AI-driven commands: it acts as the player for selectors
 * (@s, @p, position, dimension) but is allowed to run any command. Messages a
 * command sends are captured instead of spammed to the player so the agent can
 * read them as the tool result.
 */
public class ElevatedSender implements ICommandSender
{
    private final EntityPlayer player;
    private final List<String> messages = new ArrayList<String>();

    public ElevatedSender(EntityPlayer player)
    {
        this.player = player;
    }

    public List<String> getMessages()
    {
        return this.messages;
    }

    @Override
    public String getName()
    {
        return this.player.getName() + " (AI)";
    }

    @Override
    public ITextComponent getDisplayName()
    {
        return new TextComponentString(this.getName());
    }

    @Override
    public void sendMessage(ITextComponent component)
    {
        this.messages.add(component.getUnformattedText());
    }

    @Override
    public boolean canUseCommand(int permLevel, String commandName)
    {
        return true;
    }

    @Override
    public BlockPos getPosition()
    {
        return this.player.getPosition();
    }

    @Override
    public Vec3d getPositionVector()
    {
        return this.player.getPositionVector();
    }

    @Override
    public World getEntityWorld()
    {
        return this.player.getEntityWorld();
    }

    @Override
    public Entity getCommandSenderEntity()
    {
        return this.player;
    }

    @Override
    public boolean sendCommandFeedback()
    {
        return false;
    }

    @Override
    public void setCommandStat(CommandResultStats.Type type, int amount)
    {
        this.player.setCommandStat(type, amount);
    }

    @Override
    public MinecraftServer getServer()
    {
        return this.player.getServer();
    }
}
