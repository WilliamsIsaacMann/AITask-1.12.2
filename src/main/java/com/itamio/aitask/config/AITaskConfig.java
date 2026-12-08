package com.itamio.aitask.config;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

public final class AITaskConfig
{
    public static Configuration config;

    public static String apiKey = "";
    public static String baseUrl = "https://opencode.ai/inference/go/openai/v1";
    public static String model = "subq-savant-1.4-free";
    public static String reasoningEffort = "high";
    public static int maxSteps = 0;
    public static int timeoutSeconds = 120;
    public static int commandPermissionLevel = 2;
    public static boolean showToolResults = false;
    public static int maxPromptLength = 32000;
    public static int contextLimit = 128000;
    public static int compactKeepMessages = 12;

    private AITaskConfig()
    {
    }

    public static void load(File file)
    {
        config = new Configuration(file);
        config.load();
        apiKey = config.getString("apiKey", "ai", "", "API key for the OpenAI-compatible endpoint. Empty = OPENCODE_API_KEY env var, else the public free-tier key.");
        baseUrl = config.getString("baseUrl", "ai", "https://opencode.ai/inference/go/openai/v1", "OpenAI-compatible base URL (without /chat/completions).");
        model = config.getString("model", "ai", "subq-savant-1.4-free", "Model id sent to the endpoint.");
        reasoningEffort = config.getString("reasoningEffort", "ai", "high", "reasoning_effort sent when the endpoint supports it. Empty = do not send.");
        maxSteps = config.getInt("maxSteps", "ai", 0, 0, 1000000, "Safety cap for the agent loop. 0 = unlimited: the AI keeps going until it stops calling tools (goal reached).");
        timeoutSeconds = config.getInt("timeoutSeconds", "ai", 120, 10, 600, "HTTP and tool timeout.");
        commandPermissionLevel = config.getInt("commandPermissionLevel", "general", 2, 0, 4, "Permission level required for /aitask and /command.");
        showToolResults = config.getBoolean("showToolResults", "general", false, "Show a one-line tool result after each /command the AI runs.");
        maxPromptLength = config.getInt("maxPromptLength", "general", 32000, 100, 32000, "Longest chat message / prompt accepted.");
        contextLimit = config.getInt("contextLimit", "ai", 128000, 0, 10000000, "Model context window in tokens. The history is summarized once it reaches half of this. 0 disables summary compaction.");
        compactKeepMessages = config.getInt("compactKeepMessages", "ai", 12, 4, 100, "How many recent messages are kept verbatim after a summary.");
        if (config.hasChanged())
        {
            config.save();
        }
    }

    public static String resolveApiKey()
    {
        if (apiKey != null && !apiKey.trim().isEmpty())
        {
            return apiKey.trim();
        }
        String env = System.getenv("OPENCODE_API_KEY");
        if (env != null && !env.trim().isEmpty())
        {
            return env.trim();
        }
        env = System.getenv("OPENCODE_ZEN_API_KEY");
        if (env != null && !env.trim().isEmpty())
        {
            return env.trim();
        }
        return "public";
    }
}
