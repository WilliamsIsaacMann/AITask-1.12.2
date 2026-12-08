package com.itamio.aitask.selftest;

import java.io.File;
import java.io.FileWriter;

import com.itamio.aitask.command.FileStorage;
import com.itamio.aitask.nbt.NbtPath;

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

            File tempDir = new File(System.getProperty("java.io.tmpdir"), "aitask-selftest-" + System.nanoTime());
            FileStorage storage = new FileStorage(tempDir);
            ok &= check(details, "file write", "ok (5 bytes)".equals(storage.write("notes/a.txt", "hello", false)));
            ok &= check(details, "file read", "hello".equals(storage.read("notes/a.txt")));
            ok &= check(details, "file append", storage.write("notes/a.txt", "!", true).startsWith("ok (6 bytes)"));
            boolean traversalRejected;
            try { storage.read("../escape.txt"); traversalRejected = false; }
            catch (Exception expected) { traversalRejected = true; }
            ok &= check(details, "file traversal rejected", traversalRejected);
            ok &= check(details, "file delete", "deleted".equals(storage.delete("notes/a.txt")));

            if (Boolean.getBoolean("aitask.selftest.ai") && !"public".equals(com.itamio.aitask.config.AITaskConfig.resolveApiKey()))
            {
                try
                {
                    com.google.gson.JsonArray messages = new com.google.gson.JsonArray();
                    com.google.gson.JsonObject prompt = new com.google.gson.JsonObject();
                    prompt.addProperty("role", "user");
                    prompt.addProperty("content", "Reply with the single word PASS.");
                    messages.add(prompt);
                    com.google.gson.JsonObject response = new com.itamio.aitask.ai.AiClient().chat(messages, null);
                    com.google.gson.JsonObject answer = response.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message");
                    String content = answer.has("content") && !answer.get("content").isJsonNull() ? answer.get("content").getAsString() : "";
                    ok &= check(details, "ai call", !content.isEmpty());
                }
                catch (Throwable t)
                {
                    ok = false;
                    details.append("ai call: ").append(t.getMessage()).append("; ");
                }
            }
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
