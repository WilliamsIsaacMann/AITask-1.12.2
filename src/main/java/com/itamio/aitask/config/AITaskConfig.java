package com.itamio.aitask.config;

import java.io.File;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.itamio.aitask.ai.ProviderCatalog;
import com.itamio.aitask.ai.ProviderCatalog.Provider;
import com.itamio.aitask.ai.ProviderCatalog.WireFormat;

import net.minecraftforge.common.config.Configuration;

public final class AITaskConfig
{
    public static final String GO_URL = "https://opencode.ai/inference/go/openai/v1";
    public static final String ZEN_URL = "https://opencode.ai/zen/v1";
    public static final String DEFAULT_MODEL = "beam-contributor";
    public static final String LEGACY_DEFAULT_MODEL = "subq-savant-1.4-free";

    public static Configuration config;

    public static String apiKey = "";
    public static String provider = "opencode-go";
    public static String baseUrl = GO_URL;
    public static String model = DEFAULT_MODEL;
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
        apiKey = config.getString("apiKey", "ai", "", "API key. Empty = OPENCODE_API_KEY / OPENCODE_ZEN_API_KEY env var, then the opencode account on this machine, then the public free-tier key. Can also be edited in game with /aitask configure.");
        provider = config.getString("provider", "ai", "opencode-go", "Provider id from the built-in catalog (opencode-go, opencode, zen, openai, anthropic, google, deepseek, zai, zhipuai, cline-pass, groq, mistral, xai, moonshotai, openrouter, ollama-cloud, ollama-local, lmstudio) or custom. Edit in game with /aitask configure.");
        baseUrl = config.getString("baseUrl", "ai", "", "Base URL override. Empty = the selected provider's built-in URL. Used for custom providers.");
        // Migrate the 1.0.x default (the go URL was stored even when the provider preset should win).
        if (GO_URL.equals(baseUrl) || ZEN_URL.equals(baseUrl))
        {
            baseUrl = "";
            config.get("ai", "baseUrl", "").set("");
        }
        model = config.getString("model", "ai", DEFAULT_MODEL, "Model id sent to the endpoint. The free OpenCode Go default is beam-contributor; other examples: gpt-5.4, claude-sonnet-5-5.");
        // Migrate the old 1.0/1.1 default (subq-savant-1.4-free) to the free OpenCode Go model beam-contributor.
        if (LEGACY_DEFAULT_MODEL.equals(model) || LEGACY_DEFAULT_MODEL.equals(model.trim()))
        {
            model = DEFAULT_MODEL;
            config.get("ai", "model", DEFAULT_MODEL).set(model);
        }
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

    /** The provider preset for the current provider id (never null; unknown ids map to custom). */
    public static Provider providerPreset()
    {
        return ProviderCatalog.get(provider);
    }

    /** The wire format used to speak to the current provider (custom follows the base URL heuristics). */
    public static WireFormat wireFormat()
    {
        return wireFormatFor(provider, resolveBaseUrl());
    }

    /** Wire format for an arbitrary provider id / base URL pair (used before values are saved). */
    public static WireFormat wireFormatFor(String providerId, String url)
    {
        Provider preset = ProviderCatalog.get(providerId);
        if (ProviderCatalog.CUSTOM_ID.equals(preset.id))
        {
            return guessWireFormat(url);
        }
        return preset.wire;
    }

    private static WireFormat guessWireFormat(String url)
    {
        String lower = url == null ? "" : url.toLowerCase();
        if (lower.contains("anthropic") || lower.contains("/messages"))
        {
            return WireFormat.ANTHROPIC;
        }
        if (lower.contains("generativelanguage") || lower.contains("gemini") || lower.contains(":generatecontent"))
        {
            return WireFormat.GEMINI;
        }
        return WireFormat.OPENAI;
    }

    /** The model id to send: the configured one, or the provider preset's default when empty. */
    public static String resolveModel()
    {
        String value = model == null ? "" : model.trim();
        if (!value.isEmpty())
        {
            return value;
        }
        String preset = providerPreset().defaultModel;
        return preset == null ? "" : preset;
    }

    public static String resolveBaseUrl()
    {
        String override = baseUrl == null ? "" : baseUrl.trim();
        if (!override.isEmpty())
        {
            return override;
        }
        Provider preset = providerPreset();
        if (preset.baseUrl != null && !preset.baseUrl.trim().isEmpty())
        {
            return preset.baseUrl.trim();
        }
        if ("zen".equals(provider))
        {
            return ZEN_URL;
        }
        return GO_URL;
    }

    public static String resolveApiKey()
    {
        if (apiKey != null && !apiKey.trim().isEmpty())
        {
            return apiKey.trim();
        }
        String presetEnv = providerPreset().envVar;
        if (presetEnv != null && !presetEnv.isEmpty())
        {
            String env = System.getenv(presetEnv);
            if (env != null && !env.trim().isEmpty())
            {
                return env.trim();
            }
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

    /** True when no key is configured anywhere (the request would go out as the public free tier). */
    public static boolean hasApiKey()
    {
        return !"public".equals(resolveApiKey());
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
        write("model", value);
    }

    public static void setProvider(String value)
    {
        provider = value;
        write("provider", value);
    }

    public static void setBaseUrl(String value)
    {
        baseUrl = value;
        write("baseUrl", value);
    }

    public static void setApiKey(String value)
    {
        apiKey = value;
        write("apiKey", value);
    }

    /**
     * Applies every GUI-editable field at once and persists once. The key value
     * is never logged or echoed back in messages.
     */
    public static synchronized void applyEditable(String newApiKey, String newProvider, String newBaseUrl, String newModel)
    {
        String safeProvider = newProvider == null || newProvider.trim().isEmpty() ? "opencode-go" : newProvider.trim();
        if (!ProviderCatalog.exists(safeProvider))
        {
            safeProvider = ProviderCatalog.CUSTOM_ID;
        }
        apiKey = newApiKey == null ? "" : newApiKey.trim();
        provider = safeProvider;
        baseUrl = newBaseUrl == null ? "" : newBaseUrl.trim();
        model = newModel == null ? "" : newModel.trim();
        write("apiKey", apiKey);
        write("provider", provider);
        write("baseUrl", baseUrl);
        write("model", model);
        saveNow();
    }

    private static void write(String name, String value)
    {
        if (config == null)
        {
            return;
        }
        config.get("ai", name, "").set(value);
    }

    /** Persists the configuration file if one has been loaded. */
    public static synchronized void saveNow()
    {
        if (config != null)
        {
            config.save();
        }
    }
}
