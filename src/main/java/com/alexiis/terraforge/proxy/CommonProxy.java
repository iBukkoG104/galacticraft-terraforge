package com.alexiis.terraforge.proxy;

import com.alexiis.terraforge.extraplanets.HazardApplier;
import com.alexiis.terraforge.galacticraft.AtmosphereApplier;
import com.alexiis.terraforge.network.NetworkHandler;
import com.alexiis.terraforge.planet.PlanetManager;
import com.alexiis.terraforge.planet.PlanetRegistry;
import com.alexiis.terraforge.planet.PlanetSimulation;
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
        // Registered as a class for the same reason as PlanetManager: HazardApplier owns only
        // static state, so its handler is static and it has no public constructor. Registered on
        // both sides because LivingAttackEvent is fired on whichever side deals the damage; the
        // handler itself returns immediately on a remote world.
        MinecraftForge.EVENT_BUS.register(HazardApplier.class);
    }

    public void postInit(FMLPostInitializationEvent event) {
        // Post-init, so that Galacticraft and Extra-Planets have finished registering their
        // bodies and the atmosphere we record is the one they shipped, not a half-built one.
        AtmosphereApplier.captureBaselines();
        HazardApplier.captureBaselines();
        PlanetSimulation.validateConfig();
    }
}
