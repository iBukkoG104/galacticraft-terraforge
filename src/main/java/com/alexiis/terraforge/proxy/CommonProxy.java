package com.alexiis.terraforge.proxy;

import com.alexiis.terraforge.network.NetworkHandler;
import com.alexiis.terraforge.planet.PlanetManager;
import com.alexiis.terraforge.planet.PlanetRegistry;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

/** Shared initialisation for both sides. */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        PlanetRegistry.load(event.getModConfigurationDirectory());
        NetworkHandler.register();
        // Registered as a class, not an instance: PlanetManager owns only static state, so its
        // handlers are static and it has no public constructor.
        MinecraftForge.EVENT_BUS.register(PlanetManager.class);
    }

    public void init(FMLInitializationEvent event) {
    }

    public void postInit(FMLPostInitializationEvent event) {
    }
}
