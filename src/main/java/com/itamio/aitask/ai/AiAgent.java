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
        messages.add(message("user", prompt));
        JsonArray tools = buildTools();
        chat(server, player, "\u00a7b[AI] \u00a77task: \u00a7f" + shorten(prompt, 120));

        int step = 0;
        while (true)
        {
            if (AITaskConfig.maxSteps > 0 && step >= AITaskConfig.maxSteps)
            {
                chat(server, player, "\u00a7e[AI] stopped after " + AITaskConfig.maxSteps + " steps.");
                return;
            }
            step++;
            messages = maybeCompact(server, player, client, messages);
            JsonObject response = client.chat(messages, tools);
            JsonArray choices = response.getAsJsonArray("choices");
            if (choices == null || choices.size() == 0)
            {
                chat(server, player, "\u00a7c[AI] empty response from model");
                return;
            }
            JsonObject message = choices.get(0).getAsJsonObject().getAsJsonObject("message");
            String content = message.has("content") && !message.get("content").isJsonNull()
                ? message.get("content").getAsString() : "";
            if (!content.isEmpty())
            {
                chat(server, player, "\u00a7b[AI] \u00a7f" + content);
            }
            messages.add(normalizeAssistant(message, content));
            if (!message.has("tool_calls") || message.get("tool_calls").isJsonNull())
            {
                return;
            }
            for (JsonElement element : message.getAsJsonArray("tool_calls"))
            {
                JsonObject call = element.getAsJsonObject();
                String id = call.get("id").getAsString();
                JsonObject function = call.getAsJsonObject("function");
                String commandLine = "";
                try
                {
                    JsonObject args = new JsonParser().parse(function.get("arguments").getAsString()).getAsJsonObject();
                    commandLine = args.get("command").getAsString();
                }
                catch (Exception ignored)
                {
                }
                if (commandLine.trim().isEmpty())
                {
                    messages.add(toolMessage(id, "error: empty command"));
                    continue;
                }
                chat(server, player, "\u00a77[AI] \u00a7e/command " + commandLine);
                String result = runTool(server, player, commandLine);
                if (AITaskConfig.showToolResults)
                {
                    chat(server, player, "\u00a78  -> " + shorten(result, 200));
                }
                messages.add(toolMessage(id, result));
            }
        }
    }

    private static JsonObject message(String role, String content)
    {
        JsonObject message = new JsonObject();
        message.addProperty("role", role);
        message.addProperty("content", content);
        return message;
    }

    private static JsonObject toolMessage(String id, String content)
    {
        JsonObject message = new JsonObject();
        message.addProperty("role", "tool");
        message.addProperty("tool_call_id", id);
        message.addProperty("content", content);
        return message;
    }

    private static JsonArray buildTools()
    {
        JsonObject command = new JsonObject();
        command.addProperty("type", "string");
        command.addProperty("description", "One /command line to execute, e.g. 'kit save main' or 'give @p diamond 1'.");

        JsonObject properties = new JsonObject();
        properties.add("command", command);

        JsonArray required = new JsonArray();
        required.add("command");

        JsonObject parameters = new JsonObject();
        parameters.addProperty("type", "object");
        parameters.add("properties", properties);
        parameters.add("required", required);

        JsonObject function = new JsonObject();
        function.addProperty("name", "run_command");
        function.addProperty("description", "Run one Minecraft command through the /command tool and return its output.");
        function.add("parameters", parameters);

        JsonObject tool = new JsonObject();
        tool.addProperty("type", "function");
        tool.add("function", function);

        JsonArray tools = new JsonArray();
        tools.add(tool);
        return tools;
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
        while (cut < messages.size() && "tool".equals(role(messages.get(cut).getAsJsonObject())))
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

    private static String role(JsonObject message)
    {
        return message.has("role") ? message.get("role").getAsString() : "";
    }

    private static String stringValue(JsonObject object, String key)
    {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }

    private static String renderTranscript(JsonArray messages)
    {
        StringBuilder out = new StringBuilder();
        for (JsonElement element : messages)
        {
            JsonObject message = element.getAsJsonObject();
            String role = role(message);
            if ("tool".equals(role))
            {
                out.append("[tool result] ").append(shorten(stringValue(message, "content"), 500)).append('\n');
            }
            else if (message.has("tool_calls") && !message.get("tool_calls").isJsonNull())
            {
                out.append("[assistant] ").append(shorten(stringValue(message, "content"), 300)).append('\n');
                for (JsonElement call : message.getAsJsonArray("tool_calls"))
                {
                    JsonObject function = call.getAsJsonObject().getAsJsonObject("function");
                    out.append("[tool call] ").append(function.get("name").getAsString()).append(' ')
                        .append(shorten(function.get("arguments").getAsString(), 300)).append('\n');
                }
            }
            else
            {
                out.append('[').append(role).append("] ").append(shorten(stringValue(message, "content"), 1000)).append('\n');
            }
        }
        return out.toString();
    }

    /**
     * Echoes the assistant turn back to the API in a canonical shape: content is
     * always a string (never null) and tool calls carry only id/type/function.
     * Some upstreams reject a null content or unknown extra fields with a 400.
     */
    private static JsonObject normalizeAssistant(JsonObject message, String content)
    {
        JsonObject assistant = new JsonObject();
        assistant.addProperty("role", "assistant");
        assistant.addProperty("content", content == null ? "" : content);
        if (message.has("tool_calls") && !message.get("tool_calls").isJsonNull())
        {
            JsonArray calls = new JsonArray();
            for (JsonElement element : message.getAsJsonArray("tool_calls"))
            {
                JsonObject call = element.getAsJsonObject();
                JsonObject function = call.getAsJsonObject("function");
                JsonObject normalizedFunction = new JsonObject();
                normalizedFunction.addProperty("name", function.get("name").getAsString());
                normalizedFunction.addProperty("arguments", function.get("arguments").getAsString());
                JsonObject normalizedCall = new JsonObject();
                normalizedCall.addProperty("id", call.get("id").getAsString());
                normalizedCall.addProperty("type", "function");
                normalizedCall.add("function", normalizedFunction);
                calls.add(normalizedCall);
            }
            assistant.add("tool_calls", calls);
        }
        return assistant;
    }
}
