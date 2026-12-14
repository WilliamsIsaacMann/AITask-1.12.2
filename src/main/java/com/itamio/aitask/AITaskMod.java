package com.itamio.aitask;

import org.apache.logging.log4j.Logger;

import com.itamio.aitask.command.CommandAITask;
import com.itamio.aitask.command.CommandMcCommand;
import com.itamio.aitask.config.AITaskConfig;
import com.itamio.aitask.net.ConfigOpenHandler;
import com.itamio.aitask.net.ConfigOpenPacket;
import com.itamio.aitask.net.ConfigResultHandler;
import com.itamio.aitask.net.ConfigResultPacket;
import com.itamio.aitask.net.ConfigSaveHandler;
import com.itamio.aitask.net.ConfigSavePacket;
import com.itamio.aitask.net.ConfigTestHandler;
import com.itamio.aitask.net.ConfigTestPacket;
import com.itamio.aitask.net.LongChatHandler;
import com.itamio.aitask.net.LongChatPacket;
import com.itamio.aitask.proxy.CommonProxy;
import com.itamio.aitask.selftest.SelfTest;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

@Mod(modid = Tags.MOD_ID, name = Tags.MOD_NAME, version = Tags.VERSION, acceptableRemoteVersions = "*")
public class AITaskMod
{
    public static AITaskMod INSTANCE;
    public static SimpleNetworkWrapper NETWORK;
    public static Logger logger;

    @SidedProxy(clientSide = "com.itamio.aitask.proxy.ClientProxy", serverSide = "com.itamio.aitask.proxy.CommonProxy")
    public static CommonProxy proxy;

    public AITaskMod()
    {
        INSTANCE = this;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event)
    {
        logger = event.getModLog();
        AITaskConfig.load(event.getSuggestedConfigurationFile());
        NETWORK = NetworkRegistry.INSTANCE.newSimpleChannel(Tags.MOD_ID);
        NETWORK.registerMessage(LongChatHandler.class, LongChatPacket.class, 0, Side.SERVER);
        NETWORK.registerMessage(ConfigOpenHandler.class, ConfigOpenPacket.class, 1, Side.CLIENT);
        NETWORK.registerMessage(ConfigSaveHandler.class, ConfigSavePacket.class, 2, Side.SERVER);
        NETWORK.registerMessage(ConfigTestHandler.class, ConfigTestPacket.class, 3, Side.SERVER);
        NETWORK.registerMessage(ConfigResultHandler.class, ConfigResultPacket.class, 4, Side.CLIENT);
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event)
    {
        if (Boolean.getBoolean("aitask.selftest"))
        {
            SelfTest.run();
        }
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event)
    {
        event.registerServerCommand(new CommandAITask());
        event.registerServerCommand(new CommandMcCommand());
    }
}
