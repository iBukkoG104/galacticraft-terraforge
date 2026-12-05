package com.alexiis.terraforge.config;

import com.alexiis.terraforge.TerraForge;
import com.alexiis.terraforge.planet.BodyParameters;
import com.alexiis.terraforge.planet.GasType;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the per-celestial-body starting parameters from {@code config/terraforge/planets.json},
 * writing a default file on first run (specification section 5).
 *
 * <p>Keeping these out of the code is a stated requirement: further bodies must be addable without
 * recompiling. The defaults below are the specification's proposed values, which are explicitly
 * flagged there as needing in-game balancing.
 */
public final class PlanetConfigLoader {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "planets.json";

    private PlanetConfigLoader() {
    }

    /** Mutable transfer object matching the JSON layout one-to-one. */
    public static final class BodyEntry {
        public String body;
        public double baseTemperature;
        public double gravity;
        public double initialMagnetosphere;
        public double initialCoreActivity;
        public double atmosphericLossFraction;
        public double radiationBase;
        public double greenhouseSensitivity;
        public int seaLevel;
        public Map<String, Double> initialGases = new LinkedHashMap<>();
    }

    public static final class PlanetFile {
        public int schemaVersion = SCHEMA_VERSION;
        public List<BodyEntry> bodies = new ArrayList<>();
    }

    /**
     * Bump on any change to the JSON layout, and extend {@link #migrate} to fill the new field in
     * for files written by an older build. Version 2 added {@code greenhouseSensitivity};
     * version 3 replaced {@code atmosphericLossBase} with {@code atmosphericLossFraction}.
     */
    public static final int SCHEMA_VERSION = 3;

    /**
     * Loads the body parameters, creating the file with defaults if it is missing.
     *
     * @param configDir the directory from {@code FMLPreInitializationEvent#getModConfigurationDirectory}
     * @return body name to parameters; empty only if the file exists but could not be parsed
     */
    public static Map<String, BodyParameters> load(File configDir) {
        File dir = new File(configDir, "terraforge");
        File file = new File(dir, FILE_NAME);

        if (!file.exists()) {
            writeDefaults(dir, file);
        }

        PlanetFile parsed;
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            parsed = GSON.fromJson(reader, PlanetFile.class);
        } catch (IOException | JsonSyntaxException e) {
            TerraForge.LOGGER.error("Could not read {}; no planet will be terraformable until it is "
                    + "fixed or deleted so defaults can be rewritten.", file.getAbsolutePath(), e);
            return new LinkedHashMap<>();
        }

        if (parsed == null || parsed.bodies == null) {
            TerraForge.LOGGER.error("{} parsed to nothing usable; expected an object with a 'bodies' array.",
                    file.getAbsolutePath());
            return new LinkedHashMap<>();
        }

        migrate(parsed, file);

        Map<String, BodyParameters> result = new LinkedHashMap<>();
        for (BodyEntry entry : parsed.bodies) {
            if (entry == null || entry.body == null || entry.body.trim().isEmpty()) {
                TerraForge.LOGGER.warn("Skipping an entry in {} with no 'body' name.", FILE_NAME);
                continue;
            }
            String name = entry.body.trim().toLowerCase();

            Map<GasType, Double> gases = new EnumMap<>(GasType.class);
            if (entry.initialGases != null) {
                for (Map.Entry<String, Double> gasEntry : entry.initialGases.entrySet()) {
                    GasType gas = GasType.byKey(gasEntry.getKey());
                    if (gas == null) {
                        TerraForge.LOGGER.warn("Unknown gas '{}' for body '{}' in {}; ignoring it. "
                                        + "Valid keys: o2 n2 co2 ch4 ar h2o so2 trace",
                                gasEntry.getKey(), name, FILE_NAME);
                        continue;
                    }
                    gases.put(gas, gasEntry.getValue() == null ? 0.0D : gasEntry.getValue());
                }
            }

            result.put(name, new BodyParameters(name, entry.baseTemperature, entry.gravity,
                    entry.initialMagnetosphere, entry.initialCoreActivity, entry.atmosphericLossFraction,
                    entry.radiationBase, entry.greenhouseSensitivity, entry.seaLevel, gases));
        }

        TerraForge.LOGGER.info("Loaded terraforming parameters for {} celestial bodies: {}",
                result.size(), result.keySet());
        return result;
    }

    /**
     * Brings a file written by an older build up to {@link #SCHEMA_VERSION}, in place, and rewrites
     * it so the player can see and edit the new fields.
     *
     * <p>The alternative — silently substituting a default for a missing field — was rejected: a
     * body whose greenhouse sensitivity quietly fell back to 1.0 would simply be unbalanced, with
     * nothing in the file to show why. Unknown bodies do get 1.0, because there is nothing better
     * to guess, but that is a visible value in the file afterwards rather than an invisible one.
     *
     * <p>Version 3 replaced {@code atmosphericLossBase} with {@code atmosphericLossFraction}. The
     * field was renamed rather than rescaled because its <i>meaning</i> changed, from kilopascals
     * per step to a fraction of the added atmosphere per step. A rescale would have had to invent
     * a conversion factor; a rename means an old file simply has no value for the new field, which
     * is a case the migration already handles correctly.
     */
    private static void migrate(PlanetFile parsed, File file) {
        if (parsed.schemaVersion >= SCHEMA_VERSION) {
            return;
        }
        int from = parsed.schemaVersion;
        for (BodyEntry entry : parsed.bodies) {
            if (entry == null || entry.body == null) {
                continue;
            }
            String name = entry.body.trim().toLowerCase();
            if (entry.greenhouseSensitivity <= 0.0D) {
                entry.greenhouseSensitivity = defaultGreenhouseSensitivity(name);
            }
            if (entry.atmosphericLossFraction <= 0.0D) {
                entry.atmosphericLossFraction = defaultAtmosphericLossFraction(name);
            }
        }
        parsed.schemaVersion = SCHEMA_VERSION;
        try (Writer writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
            GSON.toJson(parsed, writer);
            TerraForge.LOGGER.info("Migrated {} from schema {} to {}: added greenhouseSensitivity "
                            + "and replaced atmosphericLossBase with atmosphericLossFraction.",
                    FILE_NAME, from, SCHEMA_VERSION);
        } catch (IOException e) {
            TerraForge.LOGGER.warn("Could not rewrite {} after migrating it from schema {}; the values "
                    + "are correct for this session but the file still says {}.", FILE_NAME, from, from, e);
        }
    }

    /** The shipped sensitivity for a known body, or 1.0 for anything the author added. */
    private static double defaultGreenhouseSensitivity(String bodyName) {
        if ("moon".equals(bodyName)) {
            return 1.6D;
        }
        if ("venus".equals(bodyName)) {
            return 2.3D;
        }
        return 1.0D;
    }

    /** The shipped loss fraction for a known body, or Mars's for anything the author added. */
    private static double defaultAtmosphericLossFraction(String bodyName) {
        if ("moon".equals(bodyName)) {
            return 0.00002D;
        }
        if ("venus".equals(bodyName)) {
            return 0.000002D;
        }
        return 0.00001D;
    }

    private static void writeDefaults(File dir, File file) {
        PlanetFile defaults = new PlanetFile();
        defaults.bodies.add(moon());
        defaults.bodies.add(mars());
        defaults.bodies.add(venus());

        try {
            if (!dir.exists() && !dir.mkdirs()) {
                TerraForge.LOGGER.error("Could not create {}", dir.getAbsolutePath());
                return;
            }
            try (Writer writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
                GSON.toJson(defaults, writer);
            }
            TerraForge.LOGGER.info("Wrote default planet parameters to {}", file.getAbsolutePath());
        } catch (IOException e) {
            TerraForge.LOGGER.error("Could not write default planet parameters to {}",
                    file.getAbsolutePath(), e);
        }
    }

    // Defaults from specification section 5. Flagged there as proposals to be balanced in game.

    private static BodyEntry moon() {
        BodyEntry entry = new BodyEntry();
        entry.body = "moon";
        entry.baseTemperature = -120.0D;
        entry.gravity = 0.17D;
        entry.initialMagnetosphere = 0.0D;
        entry.initialCoreActivity = 5.0D;
        // Lowest gravity of the three, so its atmosphere has the shortest life: with no
        // magnetosphere an added atmosphere e-folds away in a bit over two hours of play. That is
        // what makes a magnetosphere genuinely necessary on the Moon rather than optional.
        entry.atmosphericLossFraction = 0.00002D;
        entry.radiationBase = 80.0D;
        // Nearly at Earth's distance from the Sun, so a given amount of CO2 warms it harder than
        // it warms Mars. Needed because the Moon starts 60 C colder and has to arrive at the same
        // habitable band.
        entry.greenhouseSensitivity = 1.6D;
        entry.seaLevel = 48;
        return entry;
    }

    private static BodyEntry mars() {
        BodyEntry entry = new BodyEntry();
        entry.body = "mars";
        entry.baseTemperature = -60.0D;
        entry.gravity = 0.38D;
        entry.initialMagnetosphere = 0.0D;
        entry.initialCoreActivity = 15.0D;
        // Roughly a ten-hour atmospheric lifetime with no magnetosphere at all, against the
        // 20-40 hour target for a whole planet: felt as a drag on progress, not a wall.
        entry.atmosphericLossFraction = 0.00001D;
        entry.radiationBase = 55.0D;
        // Mars is the reference body: its sensitivity is 1.0 and the global coefficients in
        // TerraForgeConfig.climate are tuned around it.
        entry.greenhouseSensitivity = 1.0D;
        entry.seaLevel = 48;
        // Already has thin CO2, so the greenhouse effect has something to work with. The nitrogen
        // and argon are traces by pressure but they matter: Galacticraft ships Mars with
        // CO2, ARGON and NITROGEN in its atmosphere composition, and a body whose simulated gas
        // set is narrower than that would quietly drop gases Galacticraft says are there. The
        // proportions are the real ones: 95.1% CO2, 2.6% nitrogen, 1.9% argon.
        entry.initialGases.put(GasType.CO2.getKey(), 0.600D);
        entry.initialGases.put(GasType.N2.getKey(), 0.016D);
        entry.initialGases.put(GasType.AR.getKey(), 0.012D);
        return entry;
    }

    private static BodyEntry venus() {
        BodyEntry entry = new BodyEntry();
        entry.body = "venus";
        entry.baseTemperature = 460.0D;
        entry.gravity = 0.90D;
        entry.initialMagnetosphere = 0.0D;
        entry.initialCoreActivity = 60.0D;
        // Venus holds on to everything; its scenario is getting rid of an atmosphere, not
        // keeping one.
        entry.atmosphericLossFraction = 0.000002D;
        entry.radiationBase = 30.0D;
        // Twice Earth's sunlight, and the whole Venus scenario is a 440 C cooling job: the
        // scrubbing has to buy that much temperature back.
        entry.greenhouseSensitivity = 2.3D;
        entry.seaLevel = 48;
        // Venus inverts the gameplay: the problem is removing atmosphere and heat, not adding it,
        // which is what makes the scrubber branch of the machines worth building.
        entry.initialGases.put(GasType.CO2.getKey(), 8700.0D);
        entry.initialGases.put(GasType.SO2.getKey(), 200.0D);
        entry.initialGases.put(GasType.N2.getKey(), 100.0D);
        return entry;
    }
}
