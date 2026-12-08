package com.itamio.aitask.command;

import java.util.List;
import java.util.Locale;

import com.itamio.aitask.util.ElevatedSender;

import net.minecraft.command.CommandException;
import net.minecraft.command.EntitySelector;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import com.itamio.aitask.nbt.NbtPath;

/**
 * The /command tool. It runs normal Minecraft commands with full permissions
 * on behalf of the player, and adds raw helpers that work directly on NBT:
 *   run &lt;command&gt;            normal command, any permission level
 *   nbt get|set|remove self &lt;path&gt; [snbt]
 *   nbt get|set|remove block &lt;x&gt; &lt;y&gt; &lt;z&gt; &lt;path&gt; [snbt]
 *   nbt get|set|remove entity &lt;selector&gt; &lt;path&gt; [snbt]
 *   item get|set hand|offhand|&lt;slot&gt; [snbt]
 *   file list|read|write|append|delete &lt;path&gt; [content]
 * Bare lines are treated as normal commands.
 */
public final class CommandRunner
{
    private static final int MAX_RESULT = 4000;

    private CommandRunner()
    {
    }

    public static String execute(EntityPlayerMP player, String line)
    {
        if (line == null)
        {
            return "error: empty command";
        }
        String text = line.trim();
        while (text.startsWith("/"))
        {
            text = text.substring(1).trim();
        }
        if (text.isEmpty())
        {
            return "error: empty command";
        }
        String[] head = text.split("\\s+", 2);
        String sub = head[0].toLowerCase(Locale.ROOT);
        String rest = head.length > 1 ? head[1].trim() : "";
        try
        {
            switch (sub)
            {
                case "run":
                    return run(player, rest);
                case "nbt":
                    return nbt(player, rest);
                case "item":
                    return item(player, rest);
                case "file":
                    return file(player, rest);
                default:
                    return run(player, text);
            }
        }
        catch (CommandException e)
        {
            return "command error: " + e.getMessage();
        }
        catch (Throwable t)
        {
            return "error: " + t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    private static String truncate(String value)
    {
        if (value == null)
        {
            return "null";
        }
        return value.length() > MAX_RESULT ? value.substring(0, MAX_RESULT) + "...(truncated)" : value;
    }

    private static String run(EntityPlayerMP player, String command) throws CommandException
    {
        if (command.isEmpty())
        {
            return "error: usage: run <minecraft command>";
        }
        ElevatedSender sender = new ElevatedSender(player);
        int result = player.getServer().getCommandManager().executeCommand(sender, command);
        StringBuilder out = new StringBuilder("exit=").append(result);
        for (String message : sender.getMessages())
        {
            out.append(" | ").append(message);
        }
        return truncate(out.toString());
    }

    private static String nbt(EntityPlayerMP player, String rest) throws Exception
    {
        String[] head = rest.split("\\s+", 2);
        if (head.length < 2)
        {
            return "error: usage: nbt <get|set|remove> <self|block|entity> ...";
        }
        String op = head[0].toLowerCase(Locale.ROOT);
        String[] target = head[1].split("\\s+", 2);
        String kind = target[0];
        String tail = target.length > 1 ? target[1] : "";

        if ("self".equals(kind))
        {
            String[] pt = tail.split("\\s+", 2);
            if (pt[0].isEmpty())
            {
                return "error: missing path";
            }
            NBTTagCompound tag = player.writeToNBT(new NBTTagCompound());
            String result = apply(tag, op, pt[0], pt.length > 1 ? pt[1] : null);
            if (!"get".equals(op))
            {
                player.readEntityFromNBT(tag);
            }
            return result;
        }
        if ("block".equals(kind))
        {
            String[] b = tail.split("\\s+", 5);
            if (b.length < 4)
            {
                return "error: usage: nbt <op> block <x> <y> <z> <path> [snbt]";
            }
            BlockPos pos = new BlockPos(Integer.parseInt(b[0]), Integer.parseInt(b[1]), Integer.parseInt(b[2]));
            TileEntity tileEntity = player.world.getTileEntity(pos);
            if (tileEntity == null)
            {
                return "error: no tile entity at " + pos;
            }
            NBTTagCompound tag = tileEntity.writeToNBT(new NBTTagCompound());
            String result = apply(tag, op, b[3], b.length > 4 ? b[4] : null);
            if (!"get".equals(op))
            {
                tileEntity.readFromNBT(tag);
                tileEntity.markDirty();
                player.world.notifyBlockUpdate(pos, player.world.getBlockState(pos), player.world.getBlockState(pos), 3);
            }
            return result;
        }
        if ("entity".equals(kind))
        {
            String[] pt = tail.split("\\s+", 2);
            if (pt[0].isEmpty())
            {
                return "error: missing selector";
            }
            List<Entity> entities = EntitySelector.matchEntities(player, pt[0], Entity.class);
            if (entities.isEmpty())
            {
                return "error: no entity matched " + pt[0];
            }
            String[] pathValue = pt.length > 1 ? pt[1].split("\\s+", 2) : new String[0];
            if (pathValue.length == 0)
            {
                return "error: missing path";
            }
            StringBuilder out = new StringBuilder();
            for (Entity entity : entities)
            {
                NBTTagCompound tag = entity.writeToNBT(new NBTTagCompound());
                String result = apply(tag, op, pathValue[0], pathValue.length > 1 ? pathValue[1] : null);
                if (!"get".equals(op))
                {
                    entity.readFromNBT(tag);
                }
                out.append(entity.getName()).append(": ").append(result).append("; ");
            }
            return truncate(out.toString());
        }
        return "error: unknown nbt target " + kind;
    }

    private static String apply(NBTTagCompound tag, String op, String path, String value) throws Exception
    {
        if ("get".equals(op))
        {
            NBTBase base = NbtPath.get(tag, path);
            return base == null ? "null" : base.toString();
        }
        if ("remove".equals(op))
        {
            return NbtPath.remove(tag, path) ? "removed" : "error: path not found";
        }
        if ("set".equals(op))
        {
            if (value == null)
            {
                return "error: missing value";
            }
            NBTBase parsed = JsonToNBT.getTagFromJson(value);
            return NbtPath.set(tag, path, parsed) ? "ok" : "error: could not set " + path;
        }
        if ("merge".equals(op))
        {
            if (value == null)
            {
                return "error: missing value";
            }
            NBTTagCompound parsed = JsonToNBT.getTagFromJson(value);
            NBTBase existing = NbtPath.get(tag, path);
            if (existing instanceof NBTTagCompound)
            {
                ((NBTTagCompound) existing).merge(parsed);
                return "merged";
            }
            return NbtPath.set(tag, path, parsed) ? "created" : "error: could not set " + path;
        }
        return "error: unknown nbt op " + op;
    }

    private static String item(EntityPlayerMP player, String rest) throws Exception
    {
        String[] parts = rest.split("\\s+", 4);
        if (parts.length < 2)
        {
            return "error: usage: item <get|set|list> <self|hand|offhand|selector> [slot] [snbt]";
        }
        String op = parts[0].toLowerCase(Locale.ROOT);
        String target = parts[1];
        if ("hand".equals(target) || "offhand".equals(target))
        {
            boolean hand = "hand".equals(target);
            ItemStack current = hand ? player.getHeldItemMainhand() : player.getHeldItemOffhand();
            if ("get".equals(op))
            {
                return current.isEmpty() ? "empty" : current.writeToNBT(new NBTTagCompound()).toString();
            }
            if ("set".equals(op) && parts.length > 3)
            {
                ItemStack stack = new ItemStack(JsonToNBT.getTagFromJson(parts[3]));
                player.setHeldItem(hand ? net.minecraft.util.EnumHand.MAIN_HAND : net.minecraft.util.EnumHand.OFF_HAND, stack);
                player.inventoryContainer.detectAndSendChanges();
                return "ok";
            }
            return "error: usage: item <get|set> " + target + " [snbt]";
        }

        Entity entity;
        if ("self".equals(target))
        {
            entity = player;
        }
        else
        {
            List<Entity> matched = EntitySelector.matchEntities(player, target, Entity.class);
            if (matched.size() != 1)
            {
                return "error: selector matched " + matched.size() + " entities, need exactly 1";
            }
            entity = matched.get(0);
        }

        String slotText = parts.length > 2 ? parts[2] : "";
        String value = parts.length > 3 ? parts[3] : null;

        net.minecraftforge.items.IItemHandler handler = entity.getCapability(net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        if (handler != null)
        {
            if ("list".equals(op))
            {
                return listSlots(handler.getSlots(), handler::getStackInSlot);
            }
            int slot = Integer.parseInt(slotText);
            if (slot < 0 || slot >= handler.getSlots())
            {
                return "error: slot out of range 0-" + (handler.getSlots() - 1);
            }
            if ("get".equals(op))
            {
                ItemStack stack = handler.getStackInSlot(slot);
                return stack.isEmpty() ? "empty" : stack.writeToNBT(new NBTTagCompound()).toString();
            }
            if ("set".equals(op) && value != null)
            {
                handler.extractItem(slot, Integer.MAX_VALUE, false);
                handler.insertItem(slot, new ItemStack(JsonToNBT.getTagFromJson(value)), false);
                return "ok";
            }
            return "error: usage: item set <target> <slot> <snbt>";
        }

        if (entity instanceof net.minecraft.inventory.IInventory)
        {
            net.minecraft.inventory.IInventory inventory = (net.minecraft.inventory.IInventory) entity;
            if ("list".equals(op))
            {
                return listSlots(inventory.getSizeInventory(), inventory::getStackInSlot);
            }
            int slot = Integer.parseInt(slotText);
            if (slot < 0 || slot >= inventory.getSizeInventory())
            {
                return "error: slot out of range 0-" + (inventory.getSizeInventory() - 1);
            }
            if ("get".equals(op))
            {
                ItemStack stack = inventory.getStackInSlot(slot);
                return stack.isEmpty() ? "empty" : stack.writeToNBT(new NBTTagCompound()).toString();
            }
            if ("set".equals(op) && value != null)
            {
                inventory.setInventorySlotContents(slot, new ItemStack(JsonToNBT.getTagFromJson(value)));
                return "ok";
            }
            return "error: usage: item set <target> <slot> <snbt>";
        }

        // Fallback: raw Inventory-style NBT list ("Slot" tagged compounds).
        NBTTagCompound tag = entity.writeToNBT(new NBTTagCompound());
        NBTTagList inventory = tag.getTagList("Inventory", 10);
        if ("list".equals(op))
        {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < inventory.tagCount(); i++)
            {
                NBTTagCompound entry = inventory.getCompoundTagAt(i);
                out.append(entry.getByte("Slot")).append('=').append(entry.getString("id")).append(" x").append(entry.getByte("Count")).append("; ");
            }
            return truncate(out.length() == 0 ? "inventory empty" : out.toString());
        }
        int slot = Integer.parseInt(slotText);
        int index = -1;
        for (int i = 0; i < inventory.tagCount(); i++)
        {
            if (inventory.getCompoundTagAt(i).getByte("Slot") == (byte) slot)
            {
                index = i;
                break;
            }
        }
        if ("get".equals(op))
        {
            if (index < 0) return "empty";
            return new ItemStack(inventory.getCompoundTagAt(index)).writeToNBT(new NBTTagCompound()).toString();
        }
        if ("set".equals(op) && value != null)
        {
            NBTTagCompound entry = JsonToNBT.getTagFromJson(value);
            entry.setByte("Slot", (byte) slot);
            if (index >= 0)
            {
                inventory.set(index, entry);
            }
            else
            {
                inventory.appendTag(entry);
            }
            tag.setTag("Inventory", inventory);
            entity.readFromNBT(tag);
            return "ok";
        }
        return "error: usage: item set <target> <slot> <snbt>";
    }

    private interface SlotGetter
    {
        ItemStack get(int slot);
    }

    private static String listSlots(int size, SlotGetter getter)
    {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < size; i++)
        {
            ItemStack stack = getter.get(i);
            if (stack != null && !stack.isEmpty())
            {
                out.append(i).append('=').append(stack.getDisplayName()).append(" x").append(stack.getCount()).append("; ");
            }
        }
        return truncate(out.length() == 0 ? "inventory empty" : out.toString());
    }

    private static String file(EntityPlayerMP player, String rest) throws Exception
    {
        String[] head = rest.split("\\s+", 3);
        if (head.length < 1 || head[0].isEmpty())
        {
            return "error: usage: file <list|read|write|append|delete> <path> [content]";
        }
        String op = head[0].toLowerCase(Locale.ROOT);
        FileStorage storage = new FileStorage(new java.io.File(player.world.getSaveHandler().getWorldDirectory(), "aitask_files"));
        if ("list".equals(op))
        {
            return truncate(storage.list());
        }
        if (head.length < 2)
        {
            return "error: missing path";
        }
        String path = head[1];
        if ("read".equals(op))
        {
            return truncate(storage.read(path));
        }
        if ("delete".equals(op))
        {
            return storage.delete(path);
        }
        if ("write".equals(op) || "append".equals(op))
        {
            return storage.write(path, head.length > 2 ? head[2] : "", "append".equals(op));
        }
        return "error: unknown file op " + op;
    }
}
