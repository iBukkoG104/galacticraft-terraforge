package com.alexiis.terraforge.proxy;

import com.alexiis.terraforge.client.CelestialInfoOverlay;
import com.alexiis.terraforge.client.ClientPlanetStates;
import com.alexiis.terraforge.galacticraft.AtmosphereApplier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Client-only initialisation: the celestial map panel and the read-only state mirror. */
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        MinecraftForge.EVENT_BUS.register(new CelestialInfoOverlay());
        MinecraftForge.EVENT_BUS.register(new DisconnectListener());
    }

    /**
     * Drops the mirrored states when the player leaves a world, so joining a second world does
     * not briefly show the first one's planets before the first sync packet arrives.
     */
    public static final class DisconnectListener {
        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END
                    && net.minecraft.client.Minecraft.getMinecraft().world == null
                    && !ClientPlanetStates.getAll().isEmpty()) {
                ClientPlanetStates.clear();
                // Galacticraft's bodies are static singletons, so a terraformed atmosphere would
                // otherwise follow the player into the next server they join.
                AtmosphereApplier.restoreAll();
            }
        }
    }
}
