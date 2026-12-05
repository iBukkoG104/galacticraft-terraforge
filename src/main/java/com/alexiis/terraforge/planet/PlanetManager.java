package com.alexiis.terraforge.planet;

import com.alexiis.terraforge.TerraForge;
import com.alexiis.terraforge.config.TerraForgeConfig;
import com.alexiis.terraforge.extraplanets.HazardApplier;
import com.alexiis.terraforge.galacticraft.AtmosphereApplier;
import com.alexiis.terraforge.network.NetworkHandler;
import com.alexiis.terraforge.network.PacketPlanetStates;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server-side owner of the live planet states: runs the simulation tick, decides when clients
 * need an update, and keeps the phase field in step with the values.
 *
 * <p>The state is authoritative here and nowhere else (specification section 10). The tick runs
 * once per {@link TerraForgeConfig.Simulation#tickInterval} ticks per loaded dimension and does
 * nothing but arithmetic — no world scanning, per specification section 4.5.
 */
public final class PlanetManager {

    /** Body name to live state, for every terraformable dimension loaded this session. */
    private static final Map<String, PlanetState> LIVE = new LinkedHashMap<>();

    /** Last values broadcast to clients, used to decide whether anything changed enough to resend. */
    private static final Map<String, PlanetState> LAST_SENT = new LinkedHashMap<>();

    private static int tickCounter = 0;

    private PlanetManager() {
    }

    /** Every live state, keyed by body name. Mutating the values mutates the real state. */
    public static Map<String, PlanetState> getLiveStates() {
        return LIVE;
    }

    @Nullable
    public static PlanetState getState(String bodyName) {
        return bodyName == null ? null : LIVE.get(bodyName.toLowerCase());
    }

    /**
     * Clears the session caches and hands Galacticraft its planets back.
     *
     * <p>Called on server stop. The restore matters: Galacticraft's {@code CelestialBody} objects
     * are static singletons that outlive the world, so without it a terraformed Mars would still
     * be breathable in the next, untouched save opened in the same session.
     */
    public static void clear() {
        AtmosphereApplier.restoreAll();
        HazardApplier.restoreAll();
        LIVE.clear();
        LAST_SENT.clear();
        tickCounter = 0;
    }

    // ------------------------------------------------------------------
    // Start-up
    // ------------------------------------------------------------------

    /**
     * Loads every terraformable dimension once, so that each body has a state to show before
     * anybody has travelled there (specification section 16, question 9, resolved as option b).
     *
     * <p>The alternative was a server-level index of planet states kept beside the per-dimension
     * save data. That was rejected because it would hold a second copy of data the dimension's
     * {@code WorldSavedData} already owns authoritatively, and two copies of the same truth
     * eventually disagree. Loading the dimension instead means there is still exactly one state
     * per body, in the one place section 11 puts it.
     *
     * <p>The cost is a fixed number of loaded dimensions — three in v1 — each with its spawn
     * chunks in memory. That is a constant, not a leak, and it buys a celestial map that is never
     * blank. Operators who would rather not pay it can turn
     * {@link TerraForgeConfig.Simulation#preloadTerraformableDimensions} off; the map then shows
     * a placeholder for unvisited bodies.
     *
     * <p>Called from {@code FMLServerStartedEvent}, which is after the world exists and before
     * any player can log in, so the first snapshot a client receives is already complete.
     */
    public static void preloadDimensions() {
        if (!TerraForgeConfig.simulation.preloadTerraformableDimensions) {
            TerraForge.LOGGER.info("Dimension preloading is disabled; unvisited bodies will have "
                    + "no state until somebody travels there or an operator runs /terraforge load.");
            return;
        }

        int loaded = 0;
        for (String bodyName : PlanetRegistry.getKnownBodyNames()) {
            if (LIVE.containsKey(bodyName)) {
                continue;
            }
            Integer dimension = PlanetRegistry.getDimensionId(bodyName);
            if (dimension == null) {
                TerraForge.LOGGER.warn("Body '{}' is configured as terraformable but Galacticraft "
                        + "has no dimension registered for it; skipping preload.", bodyName);
                continue;
            }
            try {
                // Builds the WorldServer if it is not already up, which fires WorldEvent.Load and
                // therefore reaches onWorldLoad below. Loading an already-loaded dimension is a
                // no-op, so this is safe whatever else has happened first.
                DimensionManager.initDimension(dimension);
                loaded++;
            } catch (RuntimeException e) {
                TerraForge.LOGGER.warn("Could not preload dimension {} for body '{}'. Its state "
                        + "will be created when something else loads it.", dimension, bodyName, e);
            }
        }
        TerraForge.LOGGER.info("Preloaded {} terraformable dimension(s); tracking {}",
                loaded, LIVE.keySet());
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onWorldLoad(net.minecraftforge.event.world.WorldEvent.Load event) {
        World world = event.getWorld();
        if (world.isRemote) {
            return;
        }
        PlanetState state = PlanetStateStorage.getState(world);
        if (state != null) {
            LIVE.put(state.getBodyName(), state);
            // Straight away, so a player who arrives in the same tick does not get one tick of
            // the vanilla atmosphere before ours takes over.
            AtmosphereApplier.apply(state);
            TerraForge.LOGGER.debug("Tracking planet '{}' (dimension {}) at phase {}",
                    state.getBodyName(), world.provider.getDimension(), state.getPhase());
        }
    }

    /**
     * Stops tracking a body when its dimension unloads.
     *
     * <p>This matters for correctness, not just tidiness: the {@link PlanetState} in {@link #LIVE}
     * is the very object the dimension's {@code WorldSavedData} holds. Once that save data is
     * discarded, mutating the object changes nothing that will ever be written to disk. Dropping
     * it here makes the commands report the planet as unloaded instead of silently accepting
     * edits that evaporate.
     */
    @SubscribeEvent
    public static void onWorldUnload(net.minecraftforge.event.world.WorldEvent.Unload event) {
        World world = event.getWorld();
        if (world.isRemote) {
            return;
        }
        String bodyName = PlanetRegistry.getBodyName(world.provider.getDimension());
        if (bodyName != null && LIVE.remove(bodyName) != null) {
            LAST_SENT.remove(bodyName);
            TerraForge.LOGGER.debug("Stopped tracking planet '{}': its dimension unloaded.", bodyName);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        int interval = Math.max(1, TerraForgeConfig.simulation.tickInterval);
        if (++tickCounter < interval) {
            return;
        }
        tickCounter = 0;

        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return;
        }

        boolean phaseChanged = false;

        for (Map.Entry<String, PlanetState> entry : LIVE.entrySet()) {
            PlanetState state = entry.getValue();

            // The dynamics run first, so that everything downstream in this tick sees the values
            // the planet actually has now rather than the ones it had a second ago.
            if (PlanetSimulation.step(state, PlanetRegistry.getParameters(state.getBodyName()))) {
                markDirty(server, state.getBodyName());
            }

            // Push the state into Galacticraft before evaluating the phase, so that a command
            // issued since the last tick is in effect by the time anything reads it. Doing it
            // unconditionally rather than on change is deliberate: it is one small allocation per
            // body per second, and it means nothing can leave the two in disagreement.
            AtmosphereApplier.apply(state);
            // And the same for Extra-Planets' radiation, which also has to be re-asserted rather
            // than written once: an Extra-Planets config reload would otherwise undo it silently.
            HazardApplier.apply(state);

            TerraformPhase evaluated = state.evaluatePhase();
            TerraformPhase current = state.getPhase();

            if (evaluated != current) {
                // Regression is allowed until the point of no return is passed (section 4.4).
                boolean regressing = evaluated.ordinal() < current.ordinal();
                if (regressing && state.isIrreversible()) {
                    continue;
                }
                state.setPhase(evaluated);
                if (evaluated == TerraformPhase.F6) {
                    state.setIrreversible(true);
                }
                markDirty(server, state.getBodyName());
                announcePhase(server, state);
                phaseChanged = true;
            }
        }

        if (phaseChanged || hasDriftedBeyondThreshold()) {
            broadcast();
        }
    }

    /** Clients get the full picture on login (specification section 10). */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            NetworkHandler.sendTo(new PacketPlanetStates(PacketPlanetStates.snapshot(LIVE)),
                    (EntityPlayerMP) event.player);
        }
    }

    /** And again on every dimension change, since the player may now be on a different planet. */
    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            NetworkHandler.sendTo(new PacketPlanetStates(PacketPlanetStates.snapshot(LIVE)),
                    (EntityPlayerMP) event.player);
        }
    }

    // ------------------------------------------------------------------
    // Syncing and persistence
    // ------------------------------------------------------------------

    /** Flags a body's save data dirty so the change survives a restart. */
    public static void markDirty(MinecraftServer server, String bodyName) {
        Integer dimension = PlanetRegistry.getDimensionId(bodyName);
        if (server == null || dimension == null) {
            return;
        }
        World world = server.getWorld(dimension);
        if (world != null) {
            PlanetStateStorage data = PlanetStateStorage.get(world);
            if (data != null) {
                data.markDirty();
            }
        }
    }

    /** Pushes the current snapshot to every connected client and records what was sent. */
    public static void broadcast() {
        Map<String, PlanetState> snapshot = PacketPlanetStates.snapshot(LIVE);
        NetworkHandler.sendToAll(new PacketPlanetStates(snapshot));
        LAST_SENT.clear();
        LAST_SENT.putAll(snapshot);
    }

    private static boolean hasDriftedBeyondThreshold() {
        double threshold = Math.max(0.0D, TerraForgeConfig.simulation.syncThreshold);
        for (Map.Entry<String, PlanetState> entry : LIVE.entrySet()) {
            PlanetState now = entry.getValue();
            PlanetState then = LAST_SENT.get(entry.getKey());
            if (then == null) {
                return true;
            }
            if (differs(now.getTemperature(), then.getTemperature(), threshold)
                    || differs(now.getPressure(), then.getPressure(), threshold)
                    || differs(now.getMagnetosphere(), then.getMagnetosphere(), threshold)
                    || differs(now.getCoreActivity(), then.getCoreActivity(), threshold)
                    || differs(now.getWaterCoverage(), then.getWaterCoverage(), threshold)
                    || differs(now.getVegetationCoverage(), then.getVegetationCoverage(), threshold)) {
                return true;
            }
            for (GasType gas : GasType.values()) {
                if (differs(now.getGas(gas), then.getGas(gas), threshold)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean differs(double a, double b, double threshold) {
        return Math.abs(a - b) >= threshold;
    }

    private static void announcePhase(MinecraftServer server, PlanetState state) {
        TerraForge.LOGGER.info("Planet '{}' entered phase {}", state.getBodyName(), state.getPhase());
        TextComponentTranslation message = new TextComponentTranslation(
                "terraforge.message.phaseChanged",
                state.getBodyName(),
                new TextComponentTranslation(state.getPhase().getUnlocalizedName()));
        message.getStyle().setColor(TextFormatting.AQUA);
        server.getPlayerList().sendMessage(message);
    }
}
