package com.itamio.aitask.ai;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.itamio.aitask.ai.ProviderCatalog.WireFormat;
import com.itamio.aitask.config.AITaskConfig;

/**
 * One small HTTP client for every supported provider. The agent only ever
 * exchanges plain text messages, so each wire format is a request builder plus
 * a reply extractor:
 * - OPENAI: POST {base}/chat/completions, Authorization: Bearer, choices[0].message.content
 * - ANTHROPIC: POST {base}/v1/messages, x-api-key + anthropic-version, content[*].text
 * - GEMINI: POST {base}/v1beta/models/{model}:generateContent?key=, candidates[0].content.parts[*].text
 */
public class AiClient
{
    private static final String ANTHROPIC_VERSION = "2023-06-01";

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final String reasoningEffort;
    private final int timeoutMillis;
    private final WireFormat wire;
    private final String sessionId = UUID.randomUUID().toString();

    public AiClient()
    {
        this(snapshot());
    }

    /** Reads all config values under the config's lock so a concurrent GUI save cannot mix old and new values. */
    private AiClient(String[] values)
    {
        this(values[0], values[1], values[2], values[3], AITaskConfig.wireFormatFor(values[4], values[0]), Integer.parseInt(values[5]) * 1000);
    }

    private static String[] snapshot()
    {
        synchronized (AITaskConfig.class)
        {
            return new String[] {
                AITaskConfig.resolveBaseUrl(),
                AITaskConfig.resolveApiKey(),
                AITaskConfig.resolveModel(),
                AITaskConfig.reasoningEffort,
                AITaskConfig.provider,
                String.valueOf(AITaskConfig.timeoutSeconds)
            };
        }
    }

    /** Explicit-values client used by the configuration GUI's Test button (before anything is saved). */
    public AiClient(String baseUrl, String apiKey, String model, String reasoningEffort, WireFormat wire, int timeoutMillis)
    {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
        this.reasoningEffort = reasoningEffort;
        this.timeoutMillis = timeoutMillis;
        this.wire = wire == null ? WireFormat.OPENAI : wire;
    }

    /**
     * Sends the conversation and returns the raw provider reply object.
     * Use {@link #extractText(JsonObject)} to read the assistant text.
     * The tools array is kept for compatibility but the agent uses the text
     * protocol, so it is not sent.
     */
    public JsonObject chat(JsonArray messages, JsonArray tools) throws Exception
    {
        switch (this.wire)
        {
            case ANTHROPIC:
                return this.chatAnthropic(messages);
            case GEMINI:
                return this.chatGemini(messages);
            default:
                return this.chatOpenAi(messages);
        }
    }

    /** Quick liveness/auth probe used by the configuration GUI's Test button. */
    public String testKey() throws Exception
    {
        JsonArray messages = new JsonArray();
        JsonObject prompt = new JsonObject();
        prompt.addProperty("role", "user");
        prompt.addProperty("content", "Reply with the single word OK.");
        messages.add(prompt);
        String reply = extractText(this.chat(messages, null));
        return reply == null || reply.trim().isEmpty() ? "Connected (empty reply)" : "Connected: " + shorten(reply, 60);
    }

    // ---------------- OpenAI-compatible ----------------

    private JsonObject chatOpenAi(JsonArray messages) throws Exception
    {
        JsonObject body = new JsonObject();
        body.addProperty("model", this.model);
        body.add("messages", messages);
        body.addProperty("stream", false);
        body.addProperty("temperature", 0.2D);
        boolean sentReasoning = this.reasoningEffort != null && !this.reasoningEffort.trim().isEmpty();
        if (sentReasoning)
        {
            body.addProperty("reasoning_effort", this.reasoningEffort.trim());
        }
        String url = this.joinUrl("chat/completions");
        while (true)
        {
            try
            {
                return this.post(url, body, this::headersOpenAi);
            }
            catch (HttpStatusException e)
            {
                // Some models reject optional parameters; drop them one by one on HTTP 400.
                if (e.code != 400)
                {
                    throw e;
                }
                if (body.has("reasoning_effort"))
                {
                    body.remove("reasoning_effort");
                    continue;
                }
                if (body.has("temperature"))
                {
                    body.remove("temperature");
                    continue;
                }
                throw e;
            }
        }
    }

    private void headersOpenAi(HttpURLConnection connection)
    {
        String key = this.apiKey;
        boolean opencode = connection.getURL().toString().contains("opencode.ai");
        if ("public".equals(key) && !opencode)
        {
            key = null;
        }
        if (key == null || key.isEmpty())
        {
            key = opencode ? "public" : null;
        }
        if (key != null)
        {
            connection.setRequestProperty("Authorization", "Bearer " + key);
        }
        connection.setRequestProperty("User-Agent", "opencode/2.1.4");
        connection.setRequestProperty("x-opencode-client", "cli");
        // opencode-go routes requests by session; without this header it answers 400 MissingSessionID.
        if (connection.getURL().toString().contains("/inference/go/"))
        {
            connection.setRequestProperty("x-opencode-session", this.sessionId);
        }
    }

    // ---------------- Anthropic Messages ----------------

    private JsonObject chatAnthropic(JsonArray messages) throws Exception
    {
        String system = "";
        JsonArray turns = new JsonArray();
        for (JsonElement element : messages)
        {
            JsonObject message = element.getAsJsonObject();
            String role = message.has("role") ? message.get("role").getAsString() : "user";
            String content = message.has("content") && !message.get("content").isJsonNull()
                ? message.get("content").getAsString() : "";
            if ("system".equals(role))
            {
                system = system.isEmpty() ? content : system + "\n\n" + content;
                continue;
            }
            appendAnthropicTurn(turns, "assistant".equals(role) ? "assistant" : "user", content);
        }
        JsonObject body = new JsonObject();
        body.addProperty("model", this.model);
        body.addProperty("max_tokens", 4096);
        if (!system.isEmpty())
        {
            body.addProperty("system", system);
        }
        body.add("messages", turns);
        return this.post(this.joinUrl("v1/messages"), body, connection -> {
            connection.setRequestProperty("x-api-key", this.apiKey);
            connection.setRequestProperty("anthropic-version", ANTHROPIC_VERSION);
        });
    }

    // ---------------- Gemini generateContent ----------------

    private JsonObject chatGemini(JsonArray messages) throws Exception
    {
        String system = "";
        JsonArray contents = new JsonArray();
        for (JsonElement element : messages)
        {
            JsonObject message = element.getAsJsonObject();
            String role = message.has("role") ? message.get("role").getAsString() : "user";
            String content = message.has("content") && !message.get("content").isJsonNull()
                ? message.get("content").getAsString() : "";
            if ("system".equals(role))
            {
                system = system.isEmpty() ? content : system + "\n\n" + content;
                continue;
            }
            appendGeminiTurn(contents, "assistant".equals(role) ? "model" : "user", content);
        }
        JsonObject body = new JsonObject();
        body.add("contents", contents);
        if (!system.isEmpty())
        {
            JsonObject systemInstruction = new JsonObject();
            JsonArray parts = new JsonArray();
            JsonObject part = new JsonObject();
            part.addProperty("text", system);
            parts.add(part);
            systemInstruction.add("parts", parts);
            body.add("systemInstruction", systemInstruction);
        }
        JsonObject generation = new JsonObject();
        generation.addProperty("temperature", 0.2D);
        body.add("generationConfig", generation);
        String url = this.joinUrl("v1beta/models/" + this.model + ":generateContent")
            + (this.apiKey.isEmpty() ? "" : "?key=" + urlEncode(this.apiKey));
        return this.post(url, body, connection -> {
        });
    }

    /** Anthropic Messages turn: {"role": ..., "content": "..."}; consecutive same-role turns are merged. */
    private static void appendAnthropicTurn(JsonArray turns, String role, String content)
    {
        if (turns.size() > 0)
        {
            JsonObject last = turns.get(turns.size() - 1).getAsJsonObject();
            if (last.has("role") && role.equals(last.get("role").getAsString()) && last.has("content"))
            {
                last.addProperty("content", (last.get("content").getAsString() + "\n\n" + content).trim());
                return;
            }
        }
        JsonObject turn = new JsonObject();
        turn.addProperty("role", role);
        turn.addProperty("content", content);
        turns.add(turn);
    }

    /** Gemini content turn: {"role": ..., "parts": [{"text": ...}], merging repeated roles into one turn. */
    private static void appendGeminiTurn(JsonArray contents, String role, String content)
    {
        if (contents.size() > 0)
        {
            JsonObject last = contents.get(contents.size() - 1).getAsJsonObject();
            if (last.has("role") && role.equals(last.get("role").getAsString()) && last.has("parts"))
            {
                JsonObject part = new JsonObject();
                part.addProperty("text", content);
                last.getAsJsonArray("parts").add(part);
                return;
            }
        }
        JsonObject turn = new JsonObject();
        turn.addProperty("role", role);
        JsonArray parts = new JsonArray();
        JsonObject part = new JsonObject();
        part.addProperty("text", content);
        parts.add(part);
        turn.add("parts", parts);
        contents.add(turn);
    }

    // ---------------- shared plumbing ----------------

    private interface HeaderWriter
    {
        void write(HttpURLConnection connection);
    }

    /** Extracts the assistant text from any of the three reply shapes. */
    public static String extractText(JsonObject response)
    {
        if (response == null)
        {
            return "";
        }
        if (response.has("choices"))
        {
            JsonArray choices = response.getAsJsonArray("choices");
            if (choices != null && choices.size() > 0)
            {
                JsonObject first = choices.get(0).getAsJsonObject();
                if (first.has("message") && first.get("message").isJsonObject())
                {
                    JsonObject message = first.getAsJsonObject("message");
                    if (message.has("content") && !message.get("content").isJsonNull())
                    {
                        return message.get("content").getAsString();
                    }
                    if (message.has("reasoning_content") && !message.get("reasoning_content").isJsonNull())
                    {
                        return message.get("reasoning_content").getAsString();
                    }
                }
                if (first.has("text") && !first.get("text").isJsonNull())
                {
                    return first.get("text").getAsString();
                }
            }
            return "";
        }
        if (response.has("content"))
        {
            JsonElement content = response.get("content");
            if (content.isJsonArray())
            {
                StringBuilder out = new StringBuilder();
                for (JsonElement element : content.getAsJsonArray())
                {
                    JsonObject block = element.getAsJsonObject();
                    if (block.has("text") && !block.get("text").isJsonNull())
                    {
                        out.append(block.get("text").getAsString());
                    }
                }
                return out.toString();
            }
            return content.isJsonNull() ? "" : content.getAsString();
        }
        if (response.has("candidates"))
        {
            JsonArray candidates = response.getAsJsonArray("candidates");
            if (candidates != null && candidates.size() > 0)
            {
                JsonObject candidate = candidates.get(0).getAsJsonObject();
                if (candidate.has("content") && candidate.get("content").isJsonObject())
                {
                    JsonArray parts = candidate.getAsJsonObject("content").getAsJsonArray("parts");
                    if (parts != null)
                    {
                        StringBuilder out = new StringBuilder();
                        for (JsonElement element : parts)
                        {
                            JsonObject part = element.getAsJsonObject();
                            if (part.has("text") && !part.get("text").isJsonNull())
                            {
                                out.append(part.get("text").getAsString());
                            }
                        }
                        return out.toString();
                    }
                }
            }
        }
        return "";
    }

    /**
     * Joins the configured base URL with a path, avoiding a duplicated version
     * segment (e.g. base ".../v1" + "v1/messages" -> ".../v1/messages").
     */
    private String joinUrl(String suffix)
    {
        String base = this.baseUrl == null ? "" : this.baseUrl.trim();
        while (base.endsWith("/"))
        {
            base = base.substring(0, base.length() - 1);
        }
        int slash = suffix.indexOf('/');
        if (slash > 0)
        {
            String head = suffix.substring(0, slash);
            if (base.endsWith("/" + head))
            {
                suffix = suffix.substring(slash + 1);
            }
        }
        return base + "/" + suffix;
    }

    private JsonObject post(String url, JsonObject body, HeaderWriter headers) throws Exception
    {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(this.timeoutMillis);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json");
        headers.write(connection);
        byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream out = connection.getOutputStream())
        {
            out.write(payload);
        }
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
        StringBuilder text = new StringBuilder();
        if (stream != null)
        {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8)))
            {
                String line;
                while ((line = reader.readLine()) != null)
                {
                    text.append(line);
                }
            }
        }
        if (code < 200 || code >= 300)
        {
            throw new HttpStatusException(code, text.toString());
        }
        return new JsonParser().parse(text.toString()).getAsJsonObject();
    }

    /** Removes API keys that providers or exception messages might embed (e.g. Gemini's ?key= in a URL). */
    public static String sanitize(String message)
    {
        if (message == null)
        {
            return "";
        }
        String cleaned = message.replaceAll("(?i)((?:api[-_]?key|key|token|authorization)=)[^&\\s\"']+", "$1***");
        cleaned = cleaned.replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._\\-]+", "$1***");
        return cleaned;
    }

    private static String urlEncode(String value)
    {
        try
        {
            return java.net.URLEncoder.encode(value == null ? "" : value, "UTF-8");
        }
        catch (Exception e)
        {
            return value == null ? "" : value;
        }
    }

    private static String shorten(String value, int max)
    {
        String oneLine = value.replace('\n', ' ').trim();
        return oneLine.length() > max ? oneLine.substring(0, max) + "..." : oneLine;
    }

    public static class HttpStatusException extends Exception
    {
        public final int code;

        HttpStatusException(int code, String body)
        {
            super("HTTP " + code + ": " + (body.length() > 500 ? body.substring(0, 500) : body));
            this.code = code;
        }
    }
}
