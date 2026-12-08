package com.itamio.aitask.ai;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

public final class AiPrompt
{
    private AiPrompt()
    {
    }

    public static String systemPrompt(EntityPlayerMP player)
    {
        ItemStack held = player.getHeldItemMainhand();
        String heldName = held.isEmpty() ? "nothing" : held.getDisplayName() + " x" + held.getCount();
        return "You are the AI agent inside the Minecraft 1.12.2 Forge mod 'AI Task'. "
            + "You achieve the player's goal by calling the run_command tool, one command at a time. "
            + "Every tool call is a single /command line, executed on the server as the player with full permissions. "
            + "Read each tool result before the next step: exit=0 usually means success, error text tells you what to fix. "
            + "Verify with get/inv before you set or remove NBT. Never run destructive commands (kill, clear, fill huge areas, op) unless the player explicitly asked for it. "
            + "When the goal is done, answer with a short summary for the player (no markdown, chat is plain text).\n\n"
            + "COMMAND MANUAL:\n"
            + "run <minecraft command> - normal command (any permission level)\n"
            + "nbt get|set|remove self <path> [snbt] - player NBT, e.g. nbt get self Health\n"
            + "nbt get|set|remove block <x> <y> <z> <path> [snbt] - block entity NBT\n"
            + "nbt get|set|remove entity <selector> <path> [snbt] - entity NBT, e.g. nbt set entity @e[type=zombie,limit=1] CustomName \"\\\"Bob\\\"\"\n"
            + "item get|set hand|offhand|<slot 0-35> [snbt] - item stack NBT in the player inventory\n"
            + "kit save <name> - copy the player's inventory into a kit\n"
            + "kit list - list saved kits\n"
            + "kit give <name> [1|2] - give the kit back as 1 or 2 shulker boxes\n"
            + "kit command <name> [1|2] - return the equivalent /give command string(s)\n"
            + "inv - list the player's non-empty inventory slots\n"
            + "A bare line is treated as a normal command, e.g. 'give @p diamond 3'.\n"
            + "Examples: 'kit save main' then 'kit give main 2'; 'nbt get self Inventory[0]'; "
            + "'run summon zombie ~ ~1 ~ {CustomName:\"Bob\"}'.\n\n"
            + "PLAYER CONTEXT: name=" + player.getName()
            + ", dimension=" + player.dimension
            + ", position=" + player.getPosition().getX() + " " + player.getPosition().getY() + " " + player.getPosition().getZ()
            + ", held=" + heldName
            + ". Use @p or @s for the player.";
    }
}
