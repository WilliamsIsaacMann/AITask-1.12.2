package com.itamio.aitask.config;

import java.io.File;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraftforge.common.config.Configuration;

public final class AITaskConfig
{
    public static final String GO_URL = "https://opencode.ai/inference/go/openai/v1";
    public static final String ZEN_URL = "https://opencode.ai/zen/v1";

    public static Configuration config;

    public static String apiKey = "";
    public static String provider = "opencode-go";
    public static String baseUrl = GO_URL;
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
        apiKey = config.getString("apiKey", "ai", "", "API key. Empty = OPENCODE_API_KEY / OPENCODE_ZEN_API_KEY env var, then the opencode account on this machine, then the public free-tier key.");
        provider = config.getString("provider", "ai", "opencode-go", "opencode-go, zen or custom. zen uses https://opencode.ai/zen/v1 (free models work without a key), custom uses baseUrl.");
        baseUrl = config.getString("baseUrl", "ai", GO_URL, "OpenAI-compatible base URL used when provider=custom (without /chat/completions).");
        model = config.getString("model", "ai", "subq-savant-1.4-free", "Model id sent to the endpoint, e.g. subq-savant-1.4-free or a zen free model like big-pickle.");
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

    public static String resolveBaseUrl()
    {
        if ("zen".equals(provider))
        {
            return ZEN_URL;
        }
        if ("opencode-go".equals(provider))
        {
            return GO_URL;
        }
        return baseUrl == null || baseUrl.trim().isEmpty() ? GO_URL : baseUrl.trim();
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
        String account = readOpencodeAccountKey();
        if (account != null && !account.isEmpty())
        {
            return account;
        }
        return "public";
    }

    /** Reads the "opencode" provider key from the opencode CLI account file, if present. */
    private static String readOpencodeAccountKey()
    {
        try
        {
            String home = System.getProperty("user.home", "");
            String os = System.getProperty("os.name", "").toLowerCase();
            String[] candidates;
            if (os.contains("win"))
            {
                String appData = System.getenv("APPDATA");
                candidates = new String[] { (appData == null ? home : appData) + "/opencode/auth.json" };
            }
            else if (os.contains("mac"))
            {
                candidates = new String[] { home + "/Library/Application Support/opencode/auth.json", home + "/.local/share/opencode/auth.json" };
            }
            else
            {
                String dataHome = System.getenv("XDG_DATA_HOME");
                candidates = new String[] { (dataHome == null ? home + "/.local/share" : dataHome) + "/opencode/auth.json" };
            }
            for (String candidate : candidates)
            {
                File file = new File(candidate);
                if (!file.isFile())
                {
                    continue;
                }
                JsonObject root = new JsonParser().parse(new String(java.nio.file.Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                if (root.has("opencode") && root.get("opencode").isJsonObject())
                {
                    JsonObject entry = root.getAsJsonObject("opencode");
                    if (entry.has("key") && !entry.get("key").isJsonNull())
                    {
                        return entry.get("key").getAsString();
                    }
                }
            }
        }
        catch (Throwable ignored)
        {
        }
        return null;
    }

    public static void setModel(String value)
    {
        model = value;
        config.get("ai", "model", "subq-savant-1.4-free").set(value);
        config.save();
    }

    public static void setProvider(String value)
    {
        provider = value;
        config.get("ai", "provider", "opencode-go").set(value);
        config.save();
    }

    public static void setBaseUrl(String value)
    {
        baseUrl = value;
        config.get("ai", "baseUrl", GO_URL).set(value);
        config.save();
    }
}
