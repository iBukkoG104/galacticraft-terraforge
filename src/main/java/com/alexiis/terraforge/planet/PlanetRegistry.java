package com.alexiis.terraforge.planet;

import com.alexiis.terraforge.TerraForge;
import com.alexiis.terraforge.config.PlanetConfigLoader;
import micdoodle8.mods.galacticraft.api.galaxies.CelestialBody;
import micdoodle8.mods.galacticraft.api.galaxies.GalaxyRegistry;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Which celestial bodies TerraForge can terraform, and with what starting parameters.
 *
 * <p>Bodies are keyed by Galacticraft's {@code CelestialBody.getName()} — the bare lower-case name,
 * {@code moon}, {@code mars} or {@code venus}. Dimension IDs are resolved through
 * {@link GalaxyRegistry} at lookup time and never stored, because Galacticraft lets the user
 * reassign them in its own config: a hardcoded dimension ID would silently terraform the wrong
 * world on someone else's instance.
 */
public final class PlanetRegistry {

    private static Map<String, BodyParameters> parameters = Collections.emptyMap();

    /** Remembered from pre-init so a reload does not have to guess where the config lives. */
    private static File configDirectory;

    private PlanetRegistry() {
    }

    /** Called from pre-init with the Forge config directory. */
    public static void load(File configDir) {
        configDirectory = configDir;
        parameters = new LinkedHashMap<>(PlanetConfigLoader.load(configDir));
    }

    /** Re-reads the JSON file. Already-created {@code PlanetState}s keep their current values. */
    public static void reload() {
        if (configDirectory == null) {
            TerraForge.LOGGER.error("Cannot reload planet parameters before pre-init has run.");
            return;
        }
        load(configDirectory);
        TerraForge.LOGGER.info("Reloaded planet parameters; existing worlds keep their saved state.");
    }

    public static Set<String> getKnownBodyNames() {
        return Collections.unmodifiableSet(parameters.keySet());
    }

    @Nullable
    public static BodyParameters getParameters(String bodyName) {
        return bodyName == null ? null : parameters.get(bodyName.toLowerCase());
    }

    public static boolean isTerraformable(String bodyName) {
        return getParameters(bodyName) != null;
    }

    /**
     * The Galacticraft body name for a dimension, or {@code null} if that dimension is not a
     * registered celestial body at all (the Overworld, the Nether, another mod's dimension).
     */
    @Nullable
    public static String getBodyName(int dimensionId) {
        CelestialBody body = GalaxyRegistry.getCelestialBodyFromDimensionID(dimensionId);
        return body == null ? null : body.getName().toLowerCase();
    }

    /** The parameters for the body a world sits on, or {@code null} if it is not terraformable. */
    @Nullable
    public static BodyParameters getParametersForWorld(World world) {
        if (world == null) {
            return null;
        }
        String bodyName = getBodyName(world.provider.getDimension());
        return bodyName == null ? null : getParameters(bodyName);
    }

    /** Whether this world is one TerraForge simulates. */
    public static boolean isTerraformableWorld(World world) {
        return getParametersForWorld(world) != null;
    }

    /**
     * Galacticraft's own object for a body, or {@code null} if no registered body has that name.
     *
     * <p>This is the object whose {@code atmosphere} field drives breathability, so it is what
     * {@code AtmosphereApplier} writes to. Note that it is a <b>static singleton</b> shared by
     * every world in the JVM, and in single player by the client and the logical server alike.
     */
    @Nullable
    public static CelestialBody getCelestialBody(String bodyName) {
        if (bodyName == null) {
            return null;
        }
        String wanted = bodyName.toLowerCase();
        for (CelestialBody body : GalaxyRegistry.getAllReachableBodies()) {
            if (body.getName().toLowerCase().equals(wanted)) {
                return body;
            }
        }
        return null;
    }

    /**
     * The dimension ID currently assigned to a body, or {@code null} if it has none.
     * Used by the commands to target a planet the player is not standing on.
     */
    @Nullable
    public static Integer getDimensionId(String bodyName) {
        if (bodyName == null) {
            return null;
        }
        String wanted = bodyName.toLowerCase();
        for (CelestialBody body : GalaxyRegistry.getAllReachableBodies()) {
            if (body.getName().toLowerCase().equals(wanted)) {
                int dim = body.getDimensionID();
                return dim == 0 && !"overworld".equals(wanted) ? null : dim;
            }
        }
        return null;
    }
}
