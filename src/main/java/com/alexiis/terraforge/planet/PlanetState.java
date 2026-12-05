package com.alexiis.terraforge.planet;

import com.alexiis.terraforge.config.TerraForgeConfig;
import net.minecraft.nbt.NBTTagCompound;

import java.util.EnumMap;
import java.util.Map;

/**
 * The authoritative, persistent state of one terraformed celestial body
 * (specification section 4.1).
 *
 * <p>One instance exists per dimension, owned by {@code PlanetStateStorage} on the server. The
 * client holds read-only copies in {@code ClientPlanetStates}. Everything here is plain data plus
 * the derived accessors of section 4.2; the dynamics that move the state over time belong to
 * {@code PlanetSimulation} and arrive with M4.
 *
 * <p><b>Persistence:</b> every instance carries {@link #SCHEMA_VERSION}. {@link #readFromNBT} must
 * keep reading older layouts, so the author's test world survives format changes
 * (specification section 11).
 */
public final class PlanetState {

    /** Bump on any change to the NBT layout, and add a migration branch in {@link #readFromNBT}. */
    public static final int SCHEMA_VERSION = 1;

    private static final String TAG_SCHEMA = "SchemaVersion";
    private static final String TAG_BODY = "BodyName";
    private static final String TAG_GASES = "Gases";
    private static final String TAG_TEMPERATURE = "Temperature";
    private static final String TAG_MAGNETOSPHERE = "Magnetosphere";
    private static final String TAG_CORE = "CoreActivity";
    private static final String TAG_WATER = "WaterCoverage";
    private static final String TAG_VEGETATION = "VegetationCoverage";
    private static final String TAG_PHASE = "Phase";
    private static final String TAG_VERSION = "TerraformVersion";
    private static final String TAG_IRREVERSIBLE = "Irreversible";

    private String bodyName;
    private final Map<GasType, Double> gases = new EnumMap<>(GasType.class);
    private double temperature;
    private double magnetosphere;
    private double coreActivity;
    private double waterCoverage;
    private double vegetationCoverage;
    private TerraformPhase phase = TerraformPhase.F0;
    private int terraformVersion;
    private boolean irreversible;

    public PlanetState() {
        this.bodyName = "";
    }

    /** Builds the untouched, phase F0 starting state for a body. */
    public static PlanetState initial(BodyParameters params) {
        PlanetState state = new PlanetState();
        state.bodyName = params.getBodyName();
        state.gases.putAll(params.getInitialGases());
        state.temperature = params.getBaseTemperature();
        state.magnetosphere = params.getInitialMagnetosphere();
        state.coreActivity = params.getInitialCoreActivity();
        state.waterCoverage = 0.0D;
        state.vegetationCoverage = 0.0D;
        state.phase = TerraformPhase.F0;
        state.terraformVersion = 0;
        state.irreversible = false;
        return state;
    }

    // ------------------------------------------------------------------
    // Stored fields
    // ------------------------------------------------------------------

    public String getBodyName() {
        return this.bodyName;
    }

    public void setBodyName(String bodyName) {
        this.bodyName = bodyName == null ? "" : bodyName;
    }

    /** Partial pressure of one gas in kPa. Never negative. */
    public double getGas(GasType gas) {
        Double value = this.gases.get(gas);
        return value == null ? 0.0D : value;
    }

    public void setGas(GasType gas, double kPa) {
        this.gases.put(gas, Math.max(0.0D, kPa));
    }

    public void addGas(GasType gas, double deltaKPa) {
        this.setGas(gas, this.getGas(gas) + deltaKPa);
    }

    /** A copy of every stored partial pressure. */
    public Map<GasType, Double> getGases() {
        return new EnumMap<>(this.gases);
    }

    public double getTemperature() {
        return this.temperature;
    }

    public void setTemperature(double celsius) {
        this.temperature = clamp(celsius, -250.0D, 500.0D);
    }

    public double getMagnetosphere() {
        return this.magnetosphere;
    }

    public void setMagnetosphere(double percentOfEarth) {
        this.magnetosphere = clamp(percentOfEarth, 0.0D, 100.0D);
    }

    public double getCoreActivity() {
        return this.coreActivity;
    }

    public void setCoreActivity(double value) {
        this.coreActivity = clamp(value, 0.0D, 100.0D);
    }

    public double getWaterCoverage() {
        return this.waterCoverage;
    }

    public void setWaterCoverage(double percent) {
        this.waterCoverage = clamp(percent, 0.0D, 100.0D);
    }

    public double getVegetationCoverage() {
        return this.vegetationCoverage;
    }

    public void setVegetationCoverage(double percent) {
        this.vegetationCoverage = clamp(percent, 0.0D, 100.0D);
    }

    public TerraformPhase getPhase() {
        return this.phase;
    }

    public void setPhase(TerraformPhase phase) {
        if (phase != null && phase != this.phase) {
            this.phase = phase;
            this.terraformVersion++;
        }
    }

    /** Monotonic counter, incremented on every phase change; drives per-chunk catch-up (M5). */
    public int getTerraformVersion() {
        return this.terraformVersion;
    }

    public boolean isIrreversible() {
        return this.irreversible;
    }

    public void setIrreversible(boolean irreversible) {
        this.irreversible = irreversible;
    }

    // ------------------------------------------------------------------
    // Derived values (specification section 4.2) - recomputed, never stored
    // ------------------------------------------------------------------

    /** Total surface pressure in kPa: the sum of the partial pressures. */
    public double getPressure() {
        double total = 0.0D;
        for (Double partial : this.gases.values()) {
            if (partial != null) {
                total += partial;
            }
        }
        return total;
    }

    /**
     * Whether a player can breathe here unaided. Thresholds come from
     * {@link TerraForgeConfig.Breathability} so they stay tunable in game.
     */
    public boolean isBreathable() {
        double pressure = this.getPressure();
        return pressure >= TerraForgeConfig.breathability.minPressure
                && pressure <= TerraForgeConfig.breathability.maxPressure
                && this.getGas(GasType.O2) >= TerraForgeConfig.breathability.minOxygen
                && this.getGas(GasType.O2) <= TerraForgeConfig.breathability.maxOxygen
                && this.getGas(GasType.CO2) < TerraForgeConfig.breathability.maxCarbonDioxide
                && this.temperature >= TerraForgeConfig.breathability.minTemperature
                && this.temperature <= TerraForgeConfig.breathability.maxTemperature;
    }

    /** Whether rain or snow can fall (specification section 4.2). */
    public boolean canPrecipitate() {
        return this.getPressure() > TerraForgeConfig.precipitation.minPressure
                && this.temperature > TerraForgeConfig.precipitation.minTemperature
                && this.temperature < TerraForgeConfig.precipitation.maxTemperature
                && (this.waterCoverage > TerraForgeConfig.precipitation.minWaterCoverage
                    || this.getGas(GasType.H2O) > TerraForgeConfig.precipitation.minAtmosphericWater);
    }

    /** Whether vegetation can survive and spread (specification section 4.2). */
    public boolean isVegetationSustainable() {
        return this.getPressure() > TerraForgeConfig.vegetation.minPressure
                && this.getGas(GasType.CO2) > TerraForgeConfig.vegetation.minCarbonDioxide
                && this.temperature >= TerraForgeConfig.vegetation.minTemperature
                && this.temperature <= TerraForgeConfig.vegetation.maxTemperature
                && this.waterCoverage > TerraForgeConfig.vegetation.minWaterCoverage;
    }

    /**
     * Whether the point of no return has been reached (specification section 4.3).
     *
     * <p>All four clauses are evaluated. The fourth — biological oxygen production exceeding the
     * atmospheric loss rate — is the one that actually means something: the three coverage
     * thresholds say the planet looks alive, while this one says it can hold its own atmosphere
     * without help, which is what makes switching the machines off safe.
     *
     * <p><b>Breathability is required as well</b>, which the specification's section 4.3 list does
     * not say and which was added after a test run went straight from F1 to F6. Nothing in the
     * four clauses mentions oxygen or temperature, so a planet with 20 kPa of carbon dioxide, some
     * water and a magnetosphere satisfied all of them while being unbreathable — and because F6
     * sets {@code irreversible}, it was then locked in that state for good, with regression
     * disabled and the phase label reading Stable on a planet nobody could stand on. F6 is the
     * phase above F5 in the section 4.4 table, so it has to contain F5's condition; this makes the
     * phase ladder actually a ladder.
     *
     * <p>If the body's parameters cannot be found the fourth clause is skipped rather than failed.
     * A body present in the save but missing from {@code planets.json} is a broken configuration,
     * not a planet that should be denied a phase it has otherwise earned.
     */
    public boolean meetsPointOfNoReturn() {
        if (!this.isBreathable()) {
            return false;
        }
        if (this.vegetationCoverage < TerraForgeConfig.pointOfNoReturn.minVegetationCoverage
                || this.waterCoverage < TerraForgeConfig.pointOfNoReturn.minWaterCoverage
                || this.magnetosphere < TerraForgeConfig.pointOfNoReturn.minMagnetosphere) {
            return false;
        }
        BodyParameters params = PlanetRegistry.getParameters(this.bodyName);
        if (params == null) {
            return true;
        }
        PlanetSimulation.Derived derived = PlanetSimulation.derive(this, params);
        return derived.oxygenCapacity > derived.atmosphericLoss;
    }

    /**
     * The phase this state's values correspond to, highest first
     * (specification section 4.4). Does not mutate anything.
     */
    public TerraformPhase evaluatePhase() {
        if (this.meetsPointOfNoReturn()) {
            return TerraformPhase.F6;
        }
        if (this.isBreathable()) {
            return TerraformPhase.F5;
        }
        if (this.isVegetationSustainable()) {
            return TerraformPhase.F4;
        }
        if (this.canPrecipitate()) {
            return TerraformPhase.F3;
        }
        // Both of the lower phases are bands and not floors. See
        // TerraForgeConfig.Phases.pressurizationMaxPressure: an untouched Venus satisfies both
        // lower bounds outright and used to report F2 Warming at 460 C.
        if (this.temperature > TerraForgeConfig.phases.warmingTemperature
                && this.temperature <= TerraForgeConfig.phases.warmingMaxTemperature) {
            return TerraformPhase.F2;
        }
        if (this.getPressure() > TerraForgeConfig.phases.pressurizationPressure
                && this.getPressure() <= TerraForgeConfig.phases.pressurizationMaxPressure) {
            return TerraformPhase.F1;
        }
        return TerraformPhase.F0;
    }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------

    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setInteger(TAG_SCHEMA, SCHEMA_VERSION);
        tag.setString(TAG_BODY, this.bodyName);

        NBTTagCompound gasTag = new NBTTagCompound();
        for (Map.Entry<GasType, Double> entry : this.gases.entrySet()) {
            gasTag.setDouble(entry.getKey().getKey(), entry.getValue() == null ? 0.0D : entry.getValue());
        }
        tag.setTag(TAG_GASES, gasTag);

        tag.setDouble(TAG_TEMPERATURE, this.temperature);
        tag.setDouble(TAG_MAGNETOSPHERE, this.magnetosphere);
        tag.setDouble(TAG_CORE, this.coreActivity);
        tag.setDouble(TAG_WATER, this.waterCoverage);
        tag.setDouble(TAG_VEGETATION, this.vegetationCoverage);
        tag.setInteger(TAG_PHASE, this.phase.ordinal());
        tag.setInteger(TAG_VERSION, this.terraformVersion);
        tag.setBoolean(TAG_IRREVERSIBLE, this.irreversible);
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        // Written-schema dispatch. Tags absent from an older layout simply read as their default,
        // so version 1 needs no special casing; later versions add branches here.
        int schema = tag.hasKey(TAG_SCHEMA) ? tag.getInteger(TAG_SCHEMA) : 1;

        this.bodyName = tag.getString(TAG_BODY);

        this.gases.clear();
        NBTTagCompound gasTag = tag.getCompoundTag(TAG_GASES);
        for (GasType gas : GasType.values()) {
            if (gasTag.hasKey(gas.getKey())) {
                this.gases.put(gas, Math.max(0.0D, gasTag.getDouble(gas.getKey())));
            }
        }

        this.temperature = clamp(tag.getDouble(TAG_TEMPERATURE), -250.0D, 500.0D);
        this.magnetosphere = clamp(tag.getDouble(TAG_MAGNETOSPHERE), 0.0D, 100.0D);
        this.coreActivity = clamp(tag.getDouble(TAG_CORE), 0.0D, 100.0D);
        this.waterCoverage = clamp(tag.getDouble(TAG_WATER), 0.0D, 100.0D);
        this.vegetationCoverage = clamp(tag.getDouble(TAG_VEGETATION), 0.0D, 100.0D);
        this.phase = TerraformPhase.byOrdinal(tag.getInteger(TAG_PHASE));
        this.terraformVersion = tag.getInteger(TAG_VERSION);
        this.irreversible = tag.getBoolean(TAG_IRREVERSIBLE);

        if (schema > SCHEMA_VERSION) {
            // Reading a world last opened with a newer TerraForge: keep what we understood rather
            // than wiping the planet, and let the caller log it.
            com.alexiis.terraforge.TerraForge.LOGGER.warn(
                    "Planet state for '{}' was written by schema {} but this build understands {}."
                            + " Unknown fields were dropped.",
                    this.bodyName, schema, SCHEMA_VERSION);
        }
    }

    /** A deep copy, used to snapshot server state for change detection and for packets. */
    public PlanetState copy() {
        PlanetState copy = new PlanetState();
        copy.bodyName = this.bodyName;
        copy.gases.putAll(this.gases);
        copy.temperature = this.temperature;
        copy.magnetosphere = this.magnetosphere;
        copy.coreActivity = this.coreActivity;
        copy.waterCoverage = this.waterCoverage;
        copy.vegetationCoverage = this.vegetationCoverage;
        copy.phase = this.phase;
        copy.terraformVersion = this.terraformVersion;
        copy.irreversible = this.irreversible;
        return copy;
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value)) {
            return min;
        }
        return value < min ? min : (value > max ? max : value);
    }
}
