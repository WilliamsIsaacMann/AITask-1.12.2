package com.itamio.aitask.net;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.itamio.aitask.AITaskMod;
import com.itamio.aitask.ai.AiClient;
import com.itamio.aitask.ai.ProviderCatalog;
import com.itamio.aitask.config.AITaskConfig;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Server side: runs one small AI request with the values typed in the GUI so
 * the player can check the key before saving. The permission check runs on the
 * server thread; HTTP runs off-thread; only the final result is sent back from
 * the server thread.
 */
public class ConfigTestHandler implements IMessageHandler<ConfigTestPacket, IMessage>
{
    private static final ExecutorService EXEC = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "aitask-keytest");
        thread.setDaemon(true);
        return thread;
    });

    @Override
    public IMessage onMessage(ConfigTestPacket message, MessageContext ctx)
    {
        final EntityPlayerMP player = ctx.getServerHandler().player;
        final MinecraftServer server = player.getServer();
        if (server == null)
        {
            return null;
        }
        server.addScheduledTask(() -> {
            if (!player.canUseCommand(AITaskConfig.commandPermissionLevel, "aitask"))
            {
                AITaskMod.NETWORK.sendTo(new ConfigResultPacket(false, "You lack permission to test the AI Task configuration."), player);
                return;
            }
            ProviderCatalog.Provider preset = ProviderCatalog.get(message.provider);
            final String baseUrl = message.baseUrl == null || message.baseUrl.trim().isEmpty()
                ? (preset.baseUrl == null || preset.baseUrl.trim().isEmpty() ? AITaskConfig.GO_URL : preset.baseUrl)
                : message.baseUrl.trim();
            final String apiKey = message.apiKey == null || message.apiKey.trim().isEmpty()
                ? AITaskConfig.resolveApiKey()
                : message.apiKey.trim();
            final String model = message.model == null || message.model.trim().isEmpty()
                ? preset.defaultModel
                : message.model.trim();
            final int timeoutMillis = Math.max(20, AITaskConfig.timeoutSeconds) * 1000;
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
                server.addScheduledTask(() -> AITaskMod.NETWORK.sendTo(finalReply, player));
            });
        });
        return null;
    }

    private static String shorten(String value)
    {
        String oneLine = AiClient.sanitize(value).replace('\n', ' ').trim();
        if (oneLine.isEmpty())
        {
            oneLine = "unknown error";
        }
        return oneLine.length() > 220 ? oneLine.substring(0, 220) + "..." : oneLine;
    }
}
