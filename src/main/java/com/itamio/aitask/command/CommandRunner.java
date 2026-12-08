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
 *   kit save|list|give|command &lt;name&gt; [1|2]
 *   inv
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
                case "kit":
                    return kit(player, rest);
                case "inv":
                    return inventory(player);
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
        return "error: unknown nbt op " + op;
    }

    private static String item(EntityPlayerMP player, String rest) throws Exception
    {
        String[] head = rest.split("\\s+", 3);
        if (head.length < 2)
        {
            return "error: usage: item <get|set> <hand|offhand|slot> [snbt]";
        }
        String op = head[0].toLowerCase(Locale.ROOT);
        String where = head[1];
        ItemStack current;
        if ("hand".equals(where))
        {
            current = player.getHeldItemMainhand();
        }
        else if ("offhand".equals(where))
        {
            current = player.getHeldItemOffhand();
        }
        else
        {
            int slot = Integer.parseInt(where);
            if (slot < 0 || slot >= player.inventory.mainInventory.size())
            {
                return "error: slot out of range 0-" + (player.inventory.mainInventory.size() - 1);
            }
            current = player.inventory.mainInventory.get(slot);
        }
        if ("get".equals(op))
        {
            return current.isEmpty() ? "empty" : current.writeToNBT(new NBTTagCompound()).toString();
        }
        if ("set".equals(op))
        {
            if (head.length < 3)
            {
                return "error: missing snbt";
            }
            NBTTagCompound compound = JsonToNBT.getTagFromJson(head[2]);
            ItemStack stack = new ItemStack(compound);
            if ("hand".equals(where))
            {
                player.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, stack);
            }
            else if ("offhand".equals(where))
            {
                player.setHeldItem(net.minecraft.util.EnumHand.OFF_HAND, stack);
            }
            else
            {
                player.inventory.mainInventory.set(Integer.parseInt(where), stack);
            }
            player.inventoryContainer.detectAndSendChanges();
            return "ok";
        }
        return "error: unknown item op " + op;
    }

    private static String kit(EntityPlayerMP player, String rest) throws Exception
    {
        String[] parts = rest.split("\\s+");
        if (parts.length < 2 && !"list".equals(parts[0]))
        {
            return "error: usage: kit <save|give|command> <name> [1|2] | kit list";
        }
        String op = parts[0].toLowerCase(Locale.ROOT);
        if ("list".equals(op))
        {
            return truncate(String.join(", ", KitStorage.list(player.world)));
        }
        String name = parts[1];
        if ("save".equals(op))
        {
            int count = KitStorage.save(player, name);
            return "saved kit '" + name + "' with " + count + " stacks";
        }
        NBTTagCompound kit = KitStorage.load(player.world, name);
        if (kit == null)
        {
            return "error: no kit named '" + name + "'";
        }
        int shulkers = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
        if (shulkers == 0)
        {
            int stacks = kit.getTagList("Items", 10).tagCount();
            shulkers = stacks > 27 ? 2 : 1;
        }
        if ("command".equals(op))
        {
            return truncate(String.join("\n", KitStorage.giveCommands(kit, shulkers)));
        }
        if ("give".equals(op))
        {
            int given = 0;
            for (ItemStack shulker : KitStorage.buildShulkers(kit, shulkers))
            {
                if (!player.addItemStackToInventory(shulker))
                {
                    player.entityDropItem(shulker, 0.5F);
                }
                given++;
            }
            return "gave " + given + " shulker box(es)";
        }
        return "error: unknown kit op " + op;
    }

    private static String inventory(EntityPlayerMP player)
    {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < player.inventory.mainInventory.size(); i++)
        {
            ItemStack stack = player.inventory.mainInventory.get(i);
            if (!stack.isEmpty())
            {
                out.append(i).append('=').append(stack.getDisplayName()).append(" x").append(stack.getCount()).append("; ");
            }
        }
        return truncate(out.length() == 0 ? "inventory empty" : out.toString());
    }
}
