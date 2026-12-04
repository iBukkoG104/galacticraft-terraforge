package com.alexiis.terraforge;

import com.alexiis.terraforge.command.CommandTerraForge;
import com.alexiis.terraforge.planet.PlanetManager;
import com.alexiis.terraforge.proxy.CommonProxy;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * TerraForge - literal planetary terraforming for Galacticraft and Extra-Planets.
 *
 * <p>Dependency notes:
 * <ul>
 *   <li><b>Forge:</b> the build compiles against Forge 14.23.5.2847, which is the version
 *       RetroFuturaGradle 2.0.3 hardcodes for 1.12.2 and cannot be configured. The runtime
 *       floor is that same 2847 on purpose: the compiler then physically cannot let us reach
 *       API that a supported Forge lacks, and Galacticraft 4.0.7 declares exactly
 *       {@code required-after:forge@[14.23.5.2847,)} itself (Extra-Planets asks for even less,
 *       14.23.1.2555). A higher floor would make TerraForge the only mod in the stack to
 *       reject 2847 — the build that was Forge's recommended one for years and is still pinned
 *       by many 1.12.2 packs — with nothing gained. The dev environment cannot test a higher
 *       floor anyway, because StripLatestForgeRequirements neutralises it there.</li>
 *   <li><b>Galacticraft:</b> {@code galacticraftcore} owns the Moon, {@code galacticraftplanets}
 *       owns Mars and Venus. All three v1 target bodies therefore come from Galacticraft;
 *       Extra-Planets contributes the radiation and thermal-padding systems.</li>
 *   <li>Mod dependencies are deliberately declared without version ranges. Forge matches ranges
 *       against a mod's self-reported version string, and an over-tight range on a third-party
 *       mod shows up to the player as a bogus "missing mod" screen. The exact builds we develop
 *       and test against are pinned in {@code gradle/scripts/dependencies.gradle} instead.</li>
 * </ul>
 */
@Mod(
        modid = Tags.MOD_ID,
        name = Tags.MOD_NAME,
        version = Tags.VERSION,
        acceptedMinecraftVersions = "[1.12.2]",
        dependencies = "required-after:forge@[14.23.5.2847,);"
                + "required-after:galacticraftcore;"
                + "required-after:galacticraftplanets;"
                + "required-after:extraplanets"
)
public class TerraForge {

    public static final Logger LOGGER = LogManager.getLogger(Tags.MOD_NAME);

    @SidedProxy(
            clientSide = "com.alexiis.terraforge.proxy.ClientProxy",
            serverSide = "com.alexiis.terraforge.proxy.CommonProxy"
    )
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LOGGER.info("{} {} loading", Tags.MOD_NAME, Tags.VERSION);
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        proxy.postInit(event);
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandTerraForge());
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        // After the world exists and before any player can connect, so the first state snapshot
        // a client receives already covers every body.
        PlanetManager.preloadDimensions();
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        // Session caches only; the real state is already on disk in each dimension's save.
        PlanetManager.clear();
    }
}
