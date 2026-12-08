package com.itamio.aitask.selftest;

import java.io.FileWriter;
import java.util.List;

import com.itamio.aitask.command.KitStorage;
import com.itamio.aitask.nbt.NbtPath;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;

/**
 * Headless checks used by the GitHub Actions runtime smoke test:
 * -Daitask.selftest=true -Daitask.result=/path/result.txt
 */
public final class SelfTest
{
    private SelfTest()
    {
    }

    public static void run()
    {
        StringBuilder details = new StringBuilder();
        boolean ok = true;
        try
        {
            NBTTagCompound root = new NBTTagCompound();
            root.setInteger("a", 5);
            NBTTagList list = new NBTTagList();
            NBTTagCompound one = new NBTTagCompound();
            one.setInteger("x", 1);
            list.appendTag(one);
            NBTTagCompound two = new NBTTagCompound();
            two.setInteger("x", 2);
            list.appendTag(two);
            root.setTag("list", list);

            ok &= check(details, "get a", NbtPath.get(root, "a") instanceof NBTTagInt && ((NBTTagInt) NbtPath.get(root, "a")).getInt() == 5);
            ok &= check(details, "get list[1].x", NbtPath.get(root, "list[1].x") instanceof NBTTagInt && ((NBTTagInt) NbtPath.get(root, "list[1].x")).getInt() == 2);
            ok &= check(details, "set list[0].x", NbtPath.set(root, "list[0].x", new NBTTagInt(42)) && ((NBTTagInt) NbtPath.get(root, "list[0].x")).getInt() == 42);
            ok &= check(details, "remove a", NbtPath.remove(root, "a") && NbtPath.get(root, "a") == null);

            NBTTagCompound parsed = JsonToNBT.getTagFromJson("{display:{Name:\"hi\"}}");
            ok &= check(details, "json nbt", "hi".equals(parsed.getCompoundTag("display").getString("Name")));

            NBTTagCompound kit = new NBTTagCompound();
            NBTTagList kitItems = new NBTTagList();
            kitItems.appendTag(new ItemStack(Items.DIAMOND).writeToNBT(new NBTTagCompound()));
            kit.setTag("Items", kitItems);
            List<ItemStack> boxes = KitStorage.buildShulkers(kit, 1);
            ok &= check(details, "kit shulker", boxes.size() == 1
                && boxes.get(0).getTagCompound().getCompoundTag("BlockEntityTag").getTagList("Items", 10).tagCount() == 1);
            List<String> give = KitStorage.giveCommands(kit, 1);
            ok &= check(details, "kit command", give.size() == 1 && give.get(0).startsWith("/give @p minecraft:purple_shulker_box"));
        }
        catch (Throwable t)
        {
            ok = false;
            details.append(t).append(' ');
        }
        String marker = "AITASK_TEST_RESULT: " + (ok ? "PASS" : "FAIL");
        if (!ok && details.length() > 0)
        {
            marker = marker + " " + details;
        }
        System.out.println(marker);
        String path = System.getProperty("aitask.result", "aitask-result.txt");
        try (FileWriter writer = new FileWriter(path))
        {
            writer.write(marker + "\n");
        }
        catch (Exception e)
        {
            System.out.println("AITASK_TEST_RESULT: FAIL could not write result file " + e);
        }
    }

    private static boolean check(StringBuilder details, String name, boolean value)
    {
        if (!value)
        {
            details.append(name).append(" failed; ");
        }
        return value;
    }
}
