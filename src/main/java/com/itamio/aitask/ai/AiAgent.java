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
            messages.add(message);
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
}
