package com.alexiis.terraforge.proxy;

import com.alexiis.terraforge.galacticraft.AtmosphereApplier;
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
        // Post-init, so that Galacticraft and Extra-Planets have finished registering their
        // bodies and the atmosphere we record is the one they shipped, not a half-built one.
        AtmosphereApplier.captureBaselines();
    }
}
