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

            // Provider catalog + wire formats
            ok &= check(details, "catalog has openai", com.itamio.aitask.ai.ProviderCatalog.exists("openai"));
            ok &= check(details, "catalog has anthropic", com.itamio.aitask.ai.ProviderCatalog.exists("anthropic"));
            ok &= check(details, "catalog has gemini", com.itamio.aitask.ai.ProviderCatalog.exists("google"));
            ok &= check(details, "catalog has opencode", com.itamio.aitask.ai.ProviderCatalog.exists("opencode-go"));
            ok &= check(details, "opencode-go default model is beam-contributor", "beam-contributor".equals(com.itamio.aitask.ai.ProviderCatalog.get("opencode-go").defaultModel));
            ok &= check(details, "config default model is beam-contributor", "beam-contributor".equals(com.itamio.aitask.config.AITaskConfig.DEFAULT_MODEL));
            ok &= check(details, "catalog has cline", com.itamio.aitask.ai.ProviderCatalog.exists("cline-pass"));
            ok &= check(details, "catalog has deepseek", com.itamio.aitask.ai.ProviderCatalog.exists("deepseek"));
            ok &= check(details, "catalog has glm", com.itamio.aitask.ai.ProviderCatalog.exists("zai"));
            ok &= check(details, "catalog unknown -> custom", "custom".equals(com.itamio.aitask.ai.ProviderCatalog.get("nope").id));
            ok &= check(details, "wire anthropic", com.itamio.aitask.config.AITaskConfig.wireFormatFor("anthropic", "") == com.itamio.aitask.ai.ProviderCatalog.WireFormat.ANTHROPIC);
            ok &= check(details, "wire gemini", com.itamio.aitask.config.AITaskConfig.wireFormatFor("google", "") == com.itamio.aitask.ai.ProviderCatalog.WireFormat.GEMINI);
            ok &= check(details, "wire openai", com.itamio.aitask.config.AITaskConfig.wireFormatFor("openai", "") == com.itamio.aitask.ai.ProviderCatalog.WireFormat.OPENAI);
            ok &= check(details, "wire custom guesses anthropic", com.itamio.aitask.config.AITaskConfig.wireFormatFor("custom", "https://api.anthropic.com") == com.itamio.aitask.ai.ProviderCatalog.WireFormat.ANTHROPIC);

            // Reply extraction for all three wire formats
            com.google.gson.JsonObject openAiReply = new com.google.gson.JsonParser().parse(
                "{\"choices\":[{\"message\":{\"content\":\"hello from openai\"}}]}").getAsJsonObject();
            ok &= check(details, "extract openai", "hello from openai".equals(com.itamio.aitask.ai.AiClient.extractText(openAiReply)));
            com.google.gson.JsonObject anthropicReply = new com.google.gson.JsonParser().parse(
                "{\"content\":[{\"type\":\"text\",\"text\":\"hello from claude\"}]}").getAsJsonObject();
            ok &= check(details, "extract anthropic", "hello from claude".equals(com.itamio.aitask.ai.AiClient.extractText(anthropicReply)));
            com.google.gson.JsonObject geminiReply = new com.google.gson.JsonParser().parse(
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"hello from gemini\"}]}}]}").getAsJsonObject();
            ok &= check(details, "extract gemini", "hello from gemini".equals(com.itamio.aitask.ai.AiClient.extractText(geminiReply)));
            ok &= check(details, "sanitize hides key",
                !com.itamio.aitask.ai.AiClient.sanitize("GET https://x/v1beta/models/m:generateContent?key=SECRET123 failed").contains("SECRET123"));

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
                    String content = com.itamio.aitask.ai.AiClient.extractText(response);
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
