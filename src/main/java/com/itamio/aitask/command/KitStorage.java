package com.itamio.aitask.command;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;

/**
 * Kits are NBT files copied from a player's inventory. A kit can be handed
 * back as one or two shulker boxes (27 slots each) or as the equivalent
 * /give command strings.
 */
public final class KitStorage
{
    private static final int SHULKER_SLOTS = 27;

    private KitStorage()
    {
    }

    private static File directory(World world)
    {
        File dir = new File(world.getSaveHandler().getWorldDirectory(), "aitask_kits");
        if (!dir.exists())
        {
            dir.mkdirs();
        }
        return dir;
    }

    private static String sanitize(String name)
    {
        return name == null ? "kit" : name.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    public static int save(EntityPlayer player, String name) throws Exception
    {
        NBTTagList items = new NBTTagList();
        int index = 0;
        for (ItemStack stack : player.inventory.mainInventory)
        {
            if (!stack.isEmpty())
            {
                NBTTagCompound entry = stack.writeToNBT(new NBTTagCompound());
                entry.setByte("Slot", (byte) index);
                items.appendTag(entry);
            }
            index++;
        }
        for (ItemStack stack : player.inventory.armorInventory)
        {
            if (!stack.isEmpty())
            {
                NBTTagCompound entry = stack.writeToNBT(new NBTTagCompound());
                entry.setByte("Slot", (byte) index);
                items.appendTag(entry);
            }
            index++;
        }
        ItemStack offhand = player.getHeldItemOffhand();
        if (!offhand.isEmpty())
        {
            NBTTagCompound entry = offhand.writeToNBT(new NBTTagCompound());
            entry.setByte("Slot", (byte) index);
            items.appendTag(entry);
        }
        NBTTagCompound root = new NBTTagCompound();
        root.setString("Owner", player.getName());
        root.setTag("Items", items);
        CompressedStreamTools.write(root, new File(directory(player.world), sanitize(name) + ".dat"));
        return items.tagCount();
    }

    public static NBTTagCompound load(World world, String name) throws Exception
    {
        File file = new File(directory(world), sanitize(name) + ".dat");
        if (!file.exists())
        {
            return null;
        }
        return CompressedStreamTools.read(file);
    }

    public static List<String> list(World world)
    {
        List<String> names = new ArrayList<String>();
        File[] files = directory(world).listFiles();
        if (files != null)
        {
            for (File file : files)
            {
                if (file.getName().endsWith(".dat"))
                {
                    names.add(file.getName().substring(0, file.getName().length() - 4));
                }
            }
        }
        return names;
    }

    /** Builds one or two shulker boxes holding the kit. */
    public static List<ItemStack> buildShulkers(NBTTagCompound kit, int shulkerCount)
    {
        List<ItemStack> out = new ArrayList<ItemStack>();
        if (kit == null)
        {
            return out;
        }
        NBTTagList source = kit.getTagList("Items", 10);
        int count = Math.max(1, Math.min(2, shulkerCount));
        for (int box = 0; box < count; box++)
        {
            NBTTagList boxItems = new NBTTagList();
            int start = box * SHULKER_SLOTS;
            int end = Math.min(source.tagCount(), start + SHULKER_SLOTS);
            for (int i = start; i < end; i++)
            {
                NBTTagCompound entry = source.getCompoundTagAt(i).copy();
                entry.setByte("Slot", (byte) (i - start));
                boxItems.appendTag(entry);
            }
            if (boxItems.tagCount() == 0)
            {
                break;
            }
            NBTTagCompound blockEntity = new NBTTagCompound();
            blockEntity.setTag("Items", boxItems);
            NBTTagCompound root = new NBTTagCompound();
            root.setTag("BlockEntityTag", blockEntity);
            ItemStack shulker = new ItemStack(Blocks.PURPLE_SHULKER_BOX);
            shulker.setTagCompound(root);
            out.add(shulker);
        }
        return out;
    }

    public static List<String> giveCommands(NBTTagCompound kit, int shulkerCount)
    {
        List<String> commands = new ArrayList<String>();
        for (ItemStack shulker : buildShulkers(kit, shulkerCount))
        {
            commands.add("/give @p minecraft:purple_shulker_box 1 0 " + shulker.getTagCompound().toString());
        }
        return commands;
    }
}
