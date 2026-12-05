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

    @Config.LangKey("terraforge.config.climate")
    @Config.Comment("Greenhouse effect, albedo and how fast the temperature follows them")
    public static Climate climate = new Climate();

    @Config.LangKey("terraforge.config.atmosphericLoss")
    @Config.Comment("How fast an atmosphere escapes into space")
    public static AtmosphericLoss atmosphericLoss = new AtmosphericLoss();

    @Config.LangKey("terraforge.config.biology")
    @Config.Comment("Vegetation growth and the carbon dioxide to oxygen exchange")
    public static Biology biology = new Biology();

    @Config.LangKey("terraforge.config.hazards")
    @Config.Comment("Radiation and pressure, including what is handed to Extra-Planets")
    public static Hazards hazards = new Hazards();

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

        @Config.Comment({"Run the dynamics: temperature, atmospheric loss, vegetation, decay.",
                "Turning this off freezes every planet at whatever values it currently has, while",
                "leaving the phases, the commands, the Galacticraft atmosphere and the panel fully",
                "working. It is the switch that separates 'the model is wrong' from 'the plumbing",
                "is wrong', and it is also how a creative test holds a planet still."})
        public boolean enableDynamics = true;

        @Config.Comment({"Largest number of simulation steps /terraforge advance will run at once.",
                "Each step is one tickInterval, so the default is a bit over four hours of",
                "simulated time in a single command."})
        @Config.RangeInt(min = 1, max = 1000000)
        public int maxAdvanceSteps = 15000;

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

        @Config.Comment({"Keep oxygen out of Galacticraft's gas list until the air is breathable.",
                "Galacticraft and Extra-Planets both decide whether to draw their heads-up displays",
                "from OxygenUtil.noAtmosphericCombustion, which is false as soon as oxygen is in the",
                "composition. On a half-terraformed planet that hides the oxygen, pressure and",
                "radiation bars all at once while the damage carries on, because the damage is",
                "judged on breathability instead. Leaving this on makes the bars disappear when",
                "they stop being needed rather than hours early. Turning it off restores",
                "Galacticraft's literal reading, at the cost of that confusion; it also lets an",
                "Oxygen Collector use the flat atmospheric rate instead of its leaf-fed mode before",
                "the planet is breathable."})
        public boolean oxygenOnlyWhenBreathable = true;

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

        @Config.Comment({"Total pressure, kPa, at or above which a pressure suit is pointless and",
                "Extra-Planets' pressure damage is cancelled on that body (open question 10).",
                "Deliberately the same as minPressure rather than the full breathability test:",
                "pressure arrives before oxygen does, so there is a window where the player still",
                "needs the mask but no longer needs the suit. That gap is the point."})
        @Config.RangeDouble(min = 0.0D, max = 1000.0D)
        public double pressureSuitSafeKpa = 60.0D;

        @Config.Comment({"Total pressure, kPa, above which a pressure suit is needed again.",
                "The safe level above is a floor, and a floor alone is wrong: `pressure >= 60` is",
                "also true of an untouched Venus at 9000 kPa, where the hazard is not too little",
                "pressure but far too much. Without this ceiling TerraForge cancelled",
                "Extra-Planets' pressure damage on a pristine Venus -- a breach of F0 parity, found",
                "on 2026-12-05 by reading the `derived` line `suit NOT needed at 9000.000 kPa`.",
                "Set well above breathability.maxPressure so the suit stays unnecessary across the",
                "whole breathable band and some way past it."})
        @Config.RangeDouble(min = 0.0D, max = 100000.0D)
        public double pressureSuitMaxKpa = 200.0D;
    }

    public static final class Climate {
        @Config.Comment({"Degrees C of warming per natural log unit of carbon dioxide in kPa.",
                "Tuned around Mars, whose greenhouseSensitivity in planets.json is 1.0: at this",
                "value 40 kPa of CO2 lifts Mars from -60 C to about +25 C."})
        public double greenhouseCarbonDioxideCoefficient = 23.0D;

        @Config.Comment({"Degrees C of warming per natural log unit of weighted methane.",
                "Lower than the carbon dioxide coefficient on purpose. Because the methane term",
                "is multiplied by methaneWarmingFactor before the logarithm, the first fraction of",
                "a kilopascal already dominates: at 23 a mere 0.5 kPa of methane was worth 62 C,",
                "which makes it unusable as a control.",
                "Raised from 12 to 18 on 2026-12-05, on the Moon's evidence. Methane is the only",
                "heat source a finished planet has, because breathability caps CO2 at 1 kPa and so",
                "caps what CO2 can be worth at about 25 C; a body starting at -120 C must get the",
                "rest from methane. At 12 the Moon needed 3.797 kPa to hold 10.67 C, which is 5.5%",
                "of its atmosphere -- above methane's real lower explosive limit in air, next to",
                "20 kPa of oxygen. At 18 the same warmth costs about 0.8 kPa, near 1% of the",
                "atmosphere. The cost is that methane is now a sharper control: see 4.2."})
        public double greenhouseMethaneCoefficient = 18.0D;

        @Config.Comment({"How much stronger methane is than carbon dioxide, per the specification.",
                "This is what makes a breathable planet possible at all: breathability requires",
                "carbon dioxide below 1 kPa, so the gas that warms the planet early cannot be the",
                "gas that keeps it warm at the end. A few kPa of methane can."})
        public double methaneWarmingFactor = 25.0D;

        @Config.Comment("Surface reflectivity of bare rock and regolith, 0 to 1")
        @Config.RangeDouble(min = 0.0D, max = 1.0D)
        public double baseAlbedo = 0.30D;

        @Config.Comment("Albedo removed at full surface water coverage: open water is dark")
        @Config.RangeDouble(min = 0.0D, max = 1.0D)
        public double waterAlbedoDrop = 0.22D;

        @Config.Comment("Albedo removed at full vegetation coverage")
        @Config.RangeDouble(min = 0.0D, max = 1.0D)
        public double vegetationAlbedoDrop = 0.12D;

        @Config.Comment({"Albedo added by a fully frozen surface: ice and frost are bright.",
                "This is the ice-albedo feedback, and it is meant to be felt. A frozen planet",
                "resists the first degrees of warming and then gives way at once when the ice",
                "goes, which is the single most dramatic moment of a terraforming run."})
        @Config.RangeDouble(min = 0.0D, max = 1.0D)
        public double iceAlbedoRise = 0.35D;

        @Config.Comment("Degrees C per unit of albedo")
        public double albedoTemperatureSensitivity = 80.0D;

        @Config.Comment({"At or below this temperature the surface is fully frozen, degrees C.",
                "Together with iceFreeTemperature this sets the width of the band the ice-albedo",
                "feedback acts over, and that width decides whether the feedback is dramatic or",
                "explosive. The gain of the loop is iceAlbedoRise * albedoTemperatureSensitivity",
                "divided by the width of this band; at or above 1 the planet becomes bistable and",
                "snaps between frozen and temperate with nothing in between. The specification's",
                "implied -10 to +5 gave a gain of 1.87, and a breathable Mars collapsed to -29 C",
                "the moment its vegetation converted away the carbon dioxide that was holding the",
                "temperature a few degrees above the tipping point. Widening the band to -40",
                "brings the gain to 0.62: still strongly self-accelerating, no longer a cliff.",
                "TerraForge checks this at start-up and warns if the values make it unstable."})
        public double iceFullyFrozenTemperature = -40.0D;

        @Config.Comment("At or above this temperature the surface carries no ice, degrees C")
        public double iceFreeTemperature = 5.0D;

        @Config.Comment({"Fraction of the gap to equilibrium the temperature closes each step.",
                "The default is about a thirty-minute time constant: fast enough that a player",
                "sees their machines working, slow enough that the planet has inertia and that",
                "overshooting a target is a real mistake rather than an instant correction."})
        @Config.RangeDouble(min = 0.0D, max = 1.0D)
        public double temperatureRelaxationPerStep = 0.0005D;

        @Config.Comment({"Magnetosphere lost per step with a dead core, percentage points.",
                "A planet never decays below the magnetosphere it started with, and nothing decays",
                "at all past the point of no return. At the default a field left unpowered with a",
                "cold core fades from full to nothing over about fourteen hours of play: long",
                "enough that a power cut is a problem to fix rather than a run to start again,",
                "short enough that a magnetosphere is something a planet has to be given."})
        @Config.RangeDouble(min = 0.0D, max = 100.0D)
        public double magnetosphereDecayPerStep = 0.002D;

        @Config.Comment({"Core activity lost per step, percentage points. A stimulated core settles",
                "back to the body's own level once nothing is driving it."})
        @Config.RangeDouble(min = 0.0D, max = 100.0D)
        public double coreActivityDecayPerStep = 0.001D;
    }

    public static final class AtmosphericLoss {
        @Config.Comment({"Divides the temperature in the loss formula: a hotter atmosphere escapes",
                "faster. At the default of 200, a planet at 200 C loses twice as fast as one at 0."})
        @Config.RangeDouble(min = 1.0D, max = 10000.0D)
        public double temperatureDivisor = 200.0D;
    }

    public static final class Biology {
        @Config.Comment({"Vegetation coverage supported per point of water coverage.",
                "At the default, the 15% water the point of no return requires supports 30%",
                "vegetation, just over the 25% it also requires: the two thresholds are meant to",
                "be reachable together and not one without the other."})
        @Config.RangeDouble(min = 0.0D, max = 100.0D)
        public double vegetationPerWaterCoverage = 2.0D;

        @Config.Comment("Fraction of the gap to the supported coverage that vegetation closes per step")
        @Config.RangeDouble(min = 0.0D, max = 1.0D)
        public double growthPerStep = 0.0002D;

        @Config.Comment({"Vegetation coverage lost per step when the climate no longer supports it.",
                "Much faster than growth, on purpose: a planet is lost more easily than gained."})
        @Config.RangeDouble(min = 0.0D, max = 100.0D)
        public double declinePerStep = 0.01D;

        @Config.Comment({"Carbon dioxide, kPa, that full vegetation coverage converts per step.",
                "This is the pump that carries a planet to breathability without machines, so it",
                "also sets how long the last phase takes: at the default, full coverage turns over",
                "about 7 kPa an hour."})
        @Config.RangeDouble(min = 0.0D, max = 100.0D)
        public double photosynthesisKpaPerStep = 0.002D;

        @Config.Comment("Oxygen produced per unit of carbon dioxide consumed")
        @Config.RangeDouble(min = 0.0D, max = 10.0D)
        public double oxygenPerCarbonDioxide = 1.0D;

        @Config.Comment({"Carbon dioxide, kPa, above the vegetation minimum at which the pump runs",
                "at full rate. Below that it tapers off linearly, reaching zero at the minimum.",
                "This is respiration: a real biosphere both fixes and releases carbon, and its net",
                "uptake falls to nothing at equilibrium. Without the taper the pump has no",
                "equilibrium at all — it drives the carbon dioxide down to the exact threshold at",
                "which vegetation dies, and then the vegetation dies, which was observed in",
                "testing and is the second time this model found a way to destroy its own",
                "success condition."})
        @Config.RangeDouble(min = 0.001D, max = 1000.0D)
        public double carbonDioxideTaperKpa = 2.0D;

        @Config.Comment({"Carbon dioxide, kPa, that the pump leaves above the level at which",
                "vegetation dies (vegetation.minCarbonDioxide).",
                "The taper above is not enough on its own. It reaches zero AT the vegetation",
                "minimum, so the pump's asymptote is the exact value that kills the biosphere:",
                "it only slows the approach, and floating-point arithmetic still lands on the",
                "threshold, after which `co2 > minimum` is false and everything dies. Measured on",
                "the Moon, whose 60% vegetation ceiling pumps hard enough to get there; Mars",
                "survived earlier tests only because 20% water caps it at a 40% ceiling.",
                "This reserve moves the asymptote clear of the threshold, so a mature biosphere",
                "settles at minimum + reserve and stays alive."})
        @Config.RangeDouble(min = 0.0D, max = 100.0D)
        public double carbonDioxideReserveKpa = 0.10D;
    }

    public static final class Hazards {
        @Config.Comment({"Pressure, kPa, at which the atmosphere alone blocks all surface radiation.",
                "The specification's formula uses 100."})
        @Config.RangeDouble(min = 1.0D, max = 10000.0D)
        public double radiationShieldingKpa = 100.0D;

        @Config.Comment({"Scale Extra-Planets' radiation on terraformed bodies by how far the",
                "planet has come. Off leaves Extra-Planets entirely alone."})
        public boolean applyToExtraPlanets = true;

        @Config.Comment({"Cancel Extra-Planets' pressure damage on a body whose pressure has reached",
                "breathability.pressureSuitSafeKpa (open question 10). Only on terraformable",
                "bodies, and only while the simulated state justifies it."})
        public boolean cancelPressureDamage = true;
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
        @Config.Comment({"Minimum carbon dioxide partial pressure, kPa.",
                "The specification proposed 0.4. Lowered because that is ten times Earth's own",
                "0.042 kPa, which would mean vegetation cannot live in air a player can breathe:",
                "breathability caps carbon dioxide at 1 kPa, so 0.4 left a corridor barely half a",
                "kilopascal wide, and the photosynthesis pump walks straight down it and kills the",
                "biosphere it belongs to. At 0.03 the corridor is thirty times wider and an",
                "Earth-like atmosphere supports plants, which it plainly should."})
        public double minCarbonDioxide = 0.03D;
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

        @Config.Comment({"And below which, kPa. The upper bound is not in the specification and was",
                "added because without it the ladder describes only planets being built up, never",
                "one being cut down: an untouched Venus has 9000 kPa and 460 C, which satisfies",
                "'pressure above 10' and 'temperature above -20' outright, so it reported phase F2",
                "Warming on a world whose entire scenario is cooling and scrubbing. A phase is a",
                "band, not a floor, and an untouched planet belongs at F0 whichever side of the",
                "habitable range it starts on."})
        public double pressurizationMaxPressure = 200.0D;

        @Config.Comment("Temperature above which the planet enters F2 Warming, degrees C")
        public double warmingTemperature = -20.0D;

        @Config.Comment("And below which, degrees C. See pressurizationMaxPressure for why.")
        public double warmingMaxTemperature = 50.0D;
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
