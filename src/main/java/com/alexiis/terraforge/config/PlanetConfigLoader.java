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
        public double atmosphericLossBase;
        public double radiationBase;
        public int seaLevel;
        public Map<String, Double> initialGases = new LinkedHashMap<>();
    }

    public static final class PlanetFile {
        public int schemaVersion = 1;
        public List<BodyEntry> bodies = new ArrayList<>();
    }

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
                    entry.initialMagnetosphere, entry.initialCoreActivity, entry.atmosphericLossBase,
                    entry.radiationBase, entry.seaLevel, gases));
        }

        TerraForge.LOGGER.info("Loaded terraforming parameters for {} celestial bodies: {}",
                result.size(), result.keySet());
        return result;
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
        // Low gravity, so atmosphere bleeds away fastest: this is what makes a magnetosphere
        // genuinely necessary on the Moon rather than optional.
        entry.atmosphericLossBase = 0.040D;
        entry.radiationBase = 80.0D;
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
        entry.atmosphericLossBase = 0.020D;
        entry.radiationBase = 55.0D;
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
        entry.atmosphericLossBase = 0.005D;
        entry.radiationBase = 30.0D;
        entry.seaLevel = 48;
        // Venus inverts the gameplay: the problem is removing atmosphere and heat, not adding it,
        // which is what makes the scrubber branch of the machines worth building.
        entry.initialGases.put(GasType.CO2.getKey(), 8700.0D);
        entry.initialGases.put(GasType.SO2.getKey(), 200.0D);
        entry.initialGases.put(GasType.N2.getKey(), 100.0D);
        return entry;
    }
}
