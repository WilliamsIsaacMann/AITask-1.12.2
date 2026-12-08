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
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.itamio.aitask.config.AITaskConfig;

public class AiClient
{
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final String reasoningEffort;
    private final int timeoutMillis;
    private final String sessionId = UUID.randomUUID().toString();

    public AiClient()
    {
        this.baseUrl = AITaskConfig.resolveBaseUrl();
        this.apiKey = AITaskConfig.resolveApiKey();
        this.model = AITaskConfig.model;
        this.reasoningEffort = AITaskConfig.reasoningEffort;
        this.timeoutMillis = AITaskConfig.timeoutSeconds * 1000;
    }

    public JsonObject chat(JsonArray messages, JsonArray tools) throws Exception
    {
        JsonObject body = new JsonObject();
        body.addProperty("model", this.model);
        body.add("messages", messages);
        body.addProperty("stream", false);
        body.addProperty("temperature", 0.2D);
        if (tools != null && tools.size() > 0)
        {
            body.add("tools", tools);
            body.addProperty("tool_choice", "auto");
        }
        boolean sentReasoning = this.reasoningEffort != null && !this.reasoningEffort.trim().isEmpty();
        if (sentReasoning)
        {
            body.addProperty("reasoning_effort", this.reasoningEffort.trim());
        }
        try
        {
            return this.post(body);
        }
        catch (HttpStatusException e)
        {
            if (sentReasoning && e.code == 400)
            {
                body.remove("reasoning_effort");
                return this.post(body);
            }
            throw e;
        }
    }

    private JsonObject post(JsonObject body) throws Exception
    {
        String url = this.baseUrl.endsWith("/") ? this.baseUrl + "chat/completions" : this.baseUrl + "/chat/completions";
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(this.timeoutMillis);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setRequestProperty("Authorization", "Bearer " + this.apiKey);
        connection.setRequestProperty("User-Agent", "opencode/2.1.4");
        connection.setRequestProperty("x-opencode-client", "cli");
        // opencode-go routes requests by session; without this header it answers 400 MissingSessionID.
        if (url.contains("/inference/go/"))
        {
            connection.setRequestProperty("x-opencode-session", this.sessionId);
        }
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
