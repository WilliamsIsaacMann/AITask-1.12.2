package com.itamio.aitask.ai;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.itamio.aitask.command.CommandRunner;
import com.itamio.aitask.config.AITaskConfig;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;

/**
 * Text-protocol agent loop. The model is asked for exactly one JSON object per
 * turn: {"command":"..."} to run one /command line or {"done":true,...} when
 * finished. This works on every OpenAI-compatible endpoint (no native tool
 * calling needed) and keeps the message history to plain user/assistant turns.
 */
public final class AiAgent
{
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "aitask-agent");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private AiAgent()
    {
    }

    public static boolean isRunning()
    {
        return RUNNING.get();
    }

    public static void start(MinecraftServer server, EntityPlayerMP player, String prompt)
    {
        if (!RUNNING.compareAndSet(false, true))
        {
            player.sendMessage(new TextComponentString("\u00a7cAn AI task is already running."));
            return;
        }
        EXEC.submit(() -> {
            try
            {
                run(server, player, prompt);
            }
            catch (Throwable t)
            {
                chat(server, player, "\u00a7c[AI] error: " + t.getMessage());
            }
            finally
            {
                RUNNING.set(false);
            }
        });
    }

    private static void run(MinecraftServer server, EntityPlayerMP player, String prompt) throws Exception
    {
        AiClient client = new AiClient();
        JsonArray messages = new JsonArray();
        messages.add(message("system", AiPrompt.systemPrompt(player)));
        messages.add(message("user", "GOAL: " + prompt));
        chat(server, player, "\u00a7b[AI] \u00a77task: \u00a7f" + shorten(prompt, 120));

        int step = 0;
        int invalidReplies = 0;
        while (true)
        {
            if (AITaskConfig.maxSteps > 0 && step >= AITaskConfig.maxSteps)
            {
                chat(server, player, "\u00a7e[AI] stopped after " + AITaskConfig.maxSteps + " steps.");
                return;
            }
            step++;
            messages = maybeCompact(server, player, client, messages);
            JsonObject response = client.chat(messages, null);
            JsonArray choices = response.getAsJsonArray("choices");
            if (choices == null || choices.size() == 0)
            {
                chat(server, player, "\u00a7c[AI] empty response from model");
                return;
            }
            JsonObject choice = choices.get(0).getAsJsonObject().getAsJsonObject("message");
            String content = choice.has("content") && !choice.get("content").isJsonNull()
                ? choice.get("content").getAsString() : "";
            messages.add(message("assistant", content));

            JsonObject action = parseAction(content);
            if (action == null)
            {
                invalidReplies++;
                if (!content.isEmpty())
                {
                    chat(server, player, "\u00a7b[AI] \u00a7f" + shorten(content, 300));
                }
                if (invalidReplies >= 3)
                {
                    chat(server, player, "\u00a7c[AI] the model keeps replying without a JSON action, stopping.");
                    return;
                }
                messages.add(message("user", "Invalid reply. Answer with exactly one JSON object: {\"command\":\"<one /command line>\"} to act, or {\"done\":true,\"summary\":\"...\"} when the goal is complete."));
                continue;
            }
            invalidReplies = 0;

            if (action.has("command") && !action.get("command").isJsonNull())
            {
                String commandLine = action.get("command").getAsString();
                if (commandLine.trim().isEmpty())
                {
                    messages.add(message("user", "TOOL RESULT: error: empty command"));
                    continue;
                }
                chat(server, player, "\u00a77[AI] \u00a7e/command " + commandLine);
                String result = runTool(server, player, commandLine);
                if (AITaskConfig.showToolResults)
                {
                    chat(server, player, "\u00a78  -> " + shorten(result, 200));
                }
                messages.add(message("user", "TOOL RESULT: " + result));
                continue;
            }

            String summary = action.has("summary") && !action.get("summary").isJsonNull()
                ? action.get("summary").getAsString() : "done";
            chat(server, player, "\u00a7b[AI] \u00a7f" + summary);
            return;
        }
    }

    /** Extracts the first JSON object from the reply, tolerating code fences or prose around it. */
    private static JsonObject parseAction(String content)
    {
        if (content == null)
        {
            return null;
        }
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end <= start)
        {
            return null;
        }
        try
        {
            JsonElement parsed = new JsonParser().parse(content.substring(start, end + 1));
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private static JsonObject message(String role, String content)
    {
        JsonObject message = new JsonObject();
        message.addProperty("role", role);
        message.addProperty("content", content == null ? "" : content);
        return message;
    }

    private static JsonArray maybeCompact(MinecraftServer server, EntityPlayerMP player, AiClient client, JsonArray messages)
    {
        int limit = AITaskConfig.contextLimit;
        if (limit <= 0 || estimateTokens(messages) < limit / 2)
        {
            return messages;
        }
        int keep = Math.max(4, AITaskConfig.compactKeepMessages);
        if (messages.size() <= keep + 3)
        {
            return messages;
        }
        int cut = messages.size() - keep;
        if (cut % 2 == 1)
        {
            cut++;
        }
        if (cut >= messages.size())
        {
            return messages;
        }
        try
        {
            JsonArray transcript = new JsonArray();
            for (int i = 2; i < cut; i++)
            {
                transcript.add(messages.get(i));
            }
            String rendered = renderTranscript(transcript);
            if (rendered.length() > 60000)
            {
                rendered = "...(earlier steps truncated)...\n" + rendered.substring(rendered.length() - 60000);
            }
            JsonArray request = new JsonArray();
            request.add(message("system", "You compact the history of an AI agent working in Minecraft. Summarize what was tried, what worked, what failed and what is left to do. Keep exact command syntax, item ids and coordinates. Reply with the summary only, max 400 words."));
            request.add(message("user", rendered));
            chat(server, player, "\u00a77[AI] context half full, summarizing earlier steps...");
            JsonObject response = client.chat(request, null);
            JsonObject summaryMessage = response.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message");
            String summary = summaryMessage.has("content") && !summaryMessage.get("content").isJsonNull()
                ? summaryMessage.get("content").getAsString() : "";
            if (summary.isEmpty())
            {
                return messages;
            }
            JsonArray rebuilt = new JsonArray();
            rebuilt.add(messages.get(0));
            rebuilt.add(messages.get(1));
            rebuilt.add(message("user", "Summary of earlier steps (the original goal above is still active):\n" + summary));
            for (int i = cut; i < messages.size(); i++)
            {
                rebuilt.add(messages.get(i));
            }
            chat(server, player, "\u00a77[AI] history summarized, continuing.");
            return rebuilt;
        }
        catch (Throwable t)
        {
            chat(server, player, "\u00a7c[AI] summary failed: " + t.getMessage());
            return messages;
        }
    }

    private static long estimateTokens(JsonArray messages)
    {
        long chars = 0;
        for (JsonElement element : messages)
        {
            chars += element.toString().length();
        }
        return chars / 4;
    }

    private static String renderTranscript(JsonArray messages)
    {
        StringBuilder out = new StringBuilder();
        for (JsonElement element : messages)
        {
            JsonObject message = element.getAsJsonObject();
            String role = message.has("role") ? message.get("role").getAsString() : "";
            String content = message.has("content") && !message.get("content").isJsonNull()
                ? message.get("content").getAsString() : "";
            out.append('[').append(role).append("] ").append(shorten(content, 800)).append('\n');
        }
        return out.toString();
    }

    private static String runTool(MinecraftServer server, EntityPlayerMP player, String commandLine)
    {
        CompletableFuture<String> future = new CompletableFuture<String>();
        server.addScheduledTask(() -> {
            try
            {
                future.complete(CommandRunner.execute(player, commandLine));
            }
            catch (Throwable t)
            {
                future.completeExceptionally(t);
            }
        });
        try
        {
            return future.get(AITaskConfig.timeoutSeconds, TimeUnit.SECONDS);
        }
        catch (Exception e)
        {
            return "error: " + e.getMessage();
        }
    }

    private static void chat(MinecraftServer server, EntityPlayerMP player, String text)
    {
        server.addScheduledTask(() -> {
            try
            {
                player.sendMessage(new TextComponentString(text));
            }
            catch (Throwable ignored)
            {
            }
        });
    }

    private static String shorten(String text, int max)
    {
        if (text == null)
        {
            return "";
        }
        String oneLine = text.replace('\n', ' ');
        return oneLine.length() > max ? oneLine.substring(0, max) + "..." : oneLine;
    }
}
