package com.alexiis.terraforge.config;

import com.alexiis.terraforge.Tags;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Tunable balance values.
 *
 * <p>Specification rule: any balance number the specification does not pin down is exposed here
 * rather than hardcoded. The per-celestial-body starting parameters are deliberately <i>not</i>
 * here — they live in {@code config/terraforge/planets.json} so bodies can be added without a
 * recompile (see {@link PlanetConfigLoader}).
 */
@Config(modid = Tags.MOD_ID, name = Tags.MOD_ID + "/general")
public final class TerraForgeConfig {

    private TerraForgeConfig() {
    }

    @Config.LangKey("terraforge.config.simulation")
    @Config.Comment("Simulation cadence and synchronisation")
    public static Simulation simulation = new Simulation();

    @Config.LangKey("terraforge.config.breathability")
    @Config.Comment("Thresholds a planet must meet for a player to breathe unaided")
    public static Breathability breathability = new Breathability();

    @Config.LangKey("terraforge.config.atmosphere")
    @Config.Comment("How the simulated state is translated into Galacticraft's atmosphere object")
    public static Atmosphere atmosphere = new Atmosphere();

    @Config.LangKey("terraforge.config.precipitation")
    @Config.Comment("Thresholds for rain and snow to be possible")
    public static Precipitation precipitation = new Precipitation();

    @Config.LangKey("terraforge.config.vegetation")
    @Config.Comment("Thresholds for vegetation to survive and spread")
    public static Vegetation vegetation = new Vegetation();

    @Config.LangKey("terraforge.config.phases")
    @Config.Comment("Entry thresholds for the lower phases")
    public static Phases phases = new Phases();

    @Config.LangKey("terraforge.config.pointOfNoReturn")
    @Config.Comment("Thresholds for a planet to become self-sustaining (phase F6)")
    public static PointOfNoReturn pointOfNoReturn = new PointOfNoReturn();

    public static final class Simulation {
        @Config.Comment({"Ticks between simulation updates per loaded dimension.",
                "The specification fixes this at 20 (one second); lower it only for testing."})
        @Config.RangeInt(min = 1, max = 1200)
        public int tickInterval = 20;

        @Config.Comment({"Minimum change in any tracked value before an unprompted state packet",
                "is sent to clients. Phase changes always sync regardless of this."})
        @Config.RangeDouble(min = 0.0D, max = 10.0D)
        public double syncThreshold = 0.25D;

        @Config.Comment({"Load every terraformable dimension when the server starts.",
                "A body's state lives in its own dimension's save data, so until that dimension",
                "has been loaded once there is nothing to read and the celestial map shows no",
                "data for it. With this on, every planet is visible from the first second.",
                "Turn it off to keep unvisited planets unloaded; their panel will then stay",
                "empty until somebody travels there or an operator runs /terraforge load."})
        @Config.RequiresMcRestart
        public boolean preloadTerraformableDimensions = true;
    }

    public static final class Atmosphere {
        @Config.Comment({"Write the simulated state into Galacticraft's CelestialBody.atmosphere.",
                "Turning this off leaves every planet exactly as Galacticraft shipped it: the",
                "simulation still runs and the commands still work, but nothing a player can",
                "feel changes. Only useful for isolating a problem."})
        public boolean applyToGalacticraft = true;

        @Config.Comment({"Pressure treated as one atmosphere, kPa. Galacticraft's relative density",
                "is our pressure divided by this, so Earth sea level comes out at 1.0."})
        @Config.RangeDouble(min = 1.0D, max = 1000.0D)
        public double oneAtmosphereKpa = 101.325D;

        @Config.Comment({"Minimum partial pressure, kPa, for a gas to count as present in",
                "Galacticraft's atmosphere composition. Presence there is a yes/no flag that",
                "drives whether parachutes deploy and whether an Oxygen Collector works.",
                "The default of 0 means any amount above zero counts, which is what reproduces",
                "Galacticraft's own composition for the Moon, Mars and Venus exactly. Raise it to",
                "require a real atmosphere before a gas registers at all."})
        @Config.RangeDouble(min = 0.0D, max = 100.0D)
        public double gasPresenceKpa = 0.0D;

        @Config.Comment({"Sulphur dioxide partial pressure, kPa, at or above which the atmosphere",
                "corrodes armour. Venus starts at 200 kPa, so it stays corrosive until scrubbed."})
        @Config.RangeDouble(min = 0.0D, max = 10000.0D)
        public double corrosiveSulphurDioxideKpa = 50.0D;

        @Config.Comment({"Wind level at one atmosphere of pressure. Cosmetic in Galacticraft: it",
                "drives how flags move. A body never goes below the wind level it shipped with."})
        @Config.RangeDouble(min = 0.0D, max = 10.0D)
        public double windLevelAtOneAtmosphere = 0.3D;
    }

    public static final class Breathability {
        @Config.Comment("Minimum total pressure, kPa")
        public double minPressure = 60.0D;
        @Config.Comment("Maximum total pressure, kPa")
        public double maxPressure = 120.0D;
        @Config.Comment("Minimum oxygen partial pressure, kPa")
        public double minOxygen = 16.0D;
        @Config.Comment("Maximum oxygen partial pressure, kPa")
        public double maxOxygen = 30.0D;
        @Config.Comment("Carbon dioxide partial pressure must stay below this, kPa")
        public double maxCarbonDioxide = 1.0D;
        @Config.Comment("Minimum mean surface temperature, degrees C")
        public double minTemperature = -20.0D;
        @Config.Comment("Maximum mean surface temperature, degrees C")
        public double maxTemperature = 50.0D;
    }

    public static final class Precipitation {
        @Config.Comment("Minimum total pressure, kPa")
        public double minPressure = 55.0D;
        @Config.Comment("Temperature must be above this, degrees C")
        public double minTemperature = 0.0D;
        @Config.Comment("Temperature must be below this, degrees C")
        public double maxTemperature = 45.0D;
        @Config.Comment("Either surface water coverage above this percentage ...")
        public double minWaterCoverage = 2.0D;
        @Config.Comment("... or atmospheric water vapour above this partial pressure, kPa")
        public double minAtmosphericWater = 0.5D;
    }

    public static final class Vegetation {
        @Config.Comment("Minimum total pressure, kPa")
        public double minPressure = 40.0D;
        @Config.Comment("Minimum carbon dioxide partial pressure, kPa")
        public double minCarbonDioxide = 0.4D;
        @Config.Comment("Minimum mean surface temperature, degrees C")
        public double minTemperature = 0.0D;
        @Config.Comment("Maximum mean surface temperature, degrees C")
        public double maxTemperature = 45.0D;
        @Config.Comment("Minimum surface water coverage, percent")
        public double minWaterCoverage = 4.0D;
    }

    public static final class Phases {
        @Config.Comment("Total pressure above which the planet enters F1 Pressurization, kPa")
        public double pressurizationPressure = 10.0D;
        @Config.Comment("Temperature above which the planet enters F2 Warming, degrees C")
        public double warmingTemperature = -20.0D;
    }

    public static final class PointOfNoReturn {
        @Config.Comment("Minimum vegetation coverage, percent")
        public double minVegetationCoverage = 25.0D;
        @Config.Comment("Minimum surface water coverage, percent")
        public double minWaterCoverage = 15.0D;
        @Config.Comment("Minimum magnetosphere strength, percent of Earth's")
        public double minMagnetosphere = 40.0D;
    }

    /** Writes edits made through the in-game config screen back to our static fields. */
    @Mod.EventBusSubscriber(modid = Tags.MOD_ID)
    public static final class ChangeListener {
        private ChangeListener() {
        }

        @SubscribeEvent
        public static void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
            if (Tags.MOD_ID.equals(event.getModID())) {
                ConfigManager.sync(Tags.MOD_ID, Config.Type.INSTANCE);
            }
        }
    }
}
