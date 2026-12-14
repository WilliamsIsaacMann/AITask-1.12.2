package com.itamio.aitask.net;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.itamio.aitask.AITaskMod;
import com.itamio.aitask.ai.AiClient;
import com.itamio.aitask.config.AITaskConfig;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Server side: runs one small AI request with the values typed in the GUI so
 * the player can check the key before saving. HTTP runs off the server thread;
 * only the final result packet is sent from it.
 */
public class ConfigTestHandler implements IMessageHandler<ConfigTestPacket, IMessage>
{
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "aitask-keytest");
        thread.setDaemon(true);
        return thread;
    });

    @Override
    public IMessage onMessage(ConfigTestPacket message, MessageContext ctx)
    {
        EntityPlayerMP player = ctx.getServerHandler().player;
        if (!player.canUseCommand(AITaskConfig.commandPermissionLevel, "aitask"))
        {
            return new ConfigResultPacket(false, "You lack permission to test the AI Task configuration.");
        }
        com.itamio.aitask.ai.ProviderCatalog.Provider preset = com.itamio.aitask.ai.ProviderCatalog.get(message.provider);
        String baseUrl = message.baseUrl == null || message.baseUrl.trim().isEmpty()
            ? (preset.baseUrl == null || preset.baseUrl.trim().isEmpty()
                ? com.itamio.aitask.config.AITaskConfig.GO_URL : preset.baseUrl)
            : message.baseUrl.trim();
        String apiKey = message.apiKey == null || message.apiKey.trim().isEmpty()
            ? AITaskConfig.resolveApiKey()
            : message.apiKey.trim();
        String model = message.model == null || message.model.trim().isEmpty()
            ? preset.defaultModel
            : message.model.trim();
        int timeoutMillis = Math.max(20, AITaskConfig.timeoutSeconds) * 1000;
        final net.minecraft.server.MinecraftServer server = player.getServer();
        EXEC.submit(() -> {
            ConfigResultPacket reply;
            try
            {
                AiClient client = new AiClient(baseUrl, apiKey, model, "",
                    AITaskConfig.wireFormatFor(message.provider, baseUrl), timeoutMillis);
                reply = new ConfigResultPacket(true, client.testKey());
            }
            catch (Throwable t)
            {
                reply = new ConfigResultPacket(false, shorten(t.getMessage()));
            }
            ConfigResultPacket finalReply = reply;
            if (server != null)
            {
                server.addScheduledTask(() -> AITaskMod.NETWORK.sendTo(finalReply, player));
            }
        });
        return null;
    }

    private static String shorten(String value)
    {
        if (value == null)
        {
            return "unknown error";
        }
        String oneLine = value.replace('\n', ' ').trim();
        return oneLine.length() > 220 ? oneLine.substring(0, 220) + "..." : oneLine;
    }
}
