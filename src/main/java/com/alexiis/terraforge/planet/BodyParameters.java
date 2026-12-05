package com.alexiis.terraforge.planet;

import java.util.EnumMap;
import java.util.Map;

/**
 * The fixed, per-celestial-body parameters a simulation starts from (specification section 5).
 *
 * <p>These are loaded from {@code config/terraforge/planets.json} rather than compiled in, so that
 * further bodies can be added without recompiling. Instances are immutable once built.
 *
 * <p>Bodies are keyed by Galacticraft's {@code CelestialBody.getName()} — the bare name, such as
 * {@code moon}, {@code mars} or {@code venus}. Dimension IDs are deliberately <b>not</b> used as
 * keys: they are configurable in Galacticraft and differ between instances.
 */
public final class BodyParameters {

    private final String bodyName;
    private final double baseTemperature;
    private final double gravity;
    private final double initialMagnetosphere;
    private final double initialCoreActivity;
    private final double atmosphericLossFraction;
    private final double radiationBase;
    private final double greenhouseSensitivity;
    private final int seaLevel;
    private final Map<GasType, Double> initialGases;

    public BodyParameters(String bodyName,
                          double baseTemperature,
                          double gravity,
                          double initialMagnetosphere,
                          double initialCoreActivity,
                          double atmosphericLossFraction,
                          double radiationBase,
                          double greenhouseSensitivity,
                          int seaLevel,
                          Map<GasType, Double> initialGases) {
        this.bodyName = bodyName;
        this.baseTemperature = baseTemperature;
        this.gravity = gravity;
        this.initialMagnetosphere = initialMagnetosphere;
        this.initialCoreActivity = initialCoreActivity;
        this.atmosphericLossFraction = atmosphericLossFraction;
        this.radiationBase = radiationBase;
        this.greenhouseSensitivity = greenhouseSensitivity;
        this.seaLevel = seaLevel;
        this.initialGases = new EnumMap<>(GasType.class);
        if (initialGases != null) {
            this.initialGases.putAll(initialGases);
        }
    }

    public String getBodyName() {
        return this.bodyName;
    }

    /** Equilibrium surface temperature with no greenhouse effect and no machines, in degrees C. */
    public double getBaseTemperature() {
        return this.baseTemperature;
    }

    /** Surface gravity as a fraction of Earth's. Divides into the atmospheric loss rate. */
    public double getGravity() {
        return this.gravity;
    }

    public double getInitialMagnetosphere() {
        return this.initialMagnetosphere;
    }

    public double getInitialCoreActivity() {
        return this.initialCoreActivity;
    }

    /**
     * Fraction of the body's <i>added</i> atmosphere that escapes per simulation step, before the
     * magnetosphere, heat and gravity terms scale it.
     *
     * <p>A fraction rather than an absolute number of kilopascals, which is how specification
     * section 4.2 reads literally. The absolute reading was implemented first and measured in
     * game, and it does not work: Mars's shipped figure strips a 40 kPa atmosphere in about
     * thirteen minutes of real time, which is faster than the temperature's own time constant, so
     * an injected atmosphere is gone before it has warmed anything and the planet cannot be moved
     * at all until a magnetosphere exists. A fraction makes the loss an exponential decay, which
     * is both the physically ordinary shape and a far better mechanic: it defines an equilibrium
     * pressure for any given rate of injection, instead of a wall. The magnetosphere then extends
     * the atmosphere's lifetime rather than being a precondition for having one.
     */
    public double getAtmosphericLossFraction() {
        return this.atmosphericLossFraction;
    }

    public double getRadiationBase() {
        return this.radiationBase;
    }

    /**
     * Multiplies this body's greenhouse response, as a proxy for how much sunlight it receives.
     *
     * <p>A single global coefficient cannot serve all three bodies, and the reason is arithmetic
     * rather than taste. Venus starts with 8700 kPa of CO2 and has to be cooled by roughly 440 C;
     * Mars starts with 0.6 kPa and has to be warmed by roughly 80. Both go through
     * {@code k * ln(1 + CO2)}, so one {@code k} that fixes Venus overheats Mars by hundreds of
     * degrees. Scaling per body is also the physically honest shape: greenhouse forcing scales with
     * the solar constant at the body's distance, which really does differ by a factor of several.
     */
    public double getGreenhouseSensitivity() {
        return this.greenhouseSensitivity;
    }

    /** The y level water fills up to once an ocean forms (specification section 8.3). */
    public int getSeaLevel() {
        return this.seaLevel;
    }

    /** Partial pressures in kPa the body starts with. The returned map is a defensive copy. */
    public Map<GasType, Double> getInitialGases() {
        return new EnumMap<>(this.initialGases);
    }

    /**
     * One starting partial pressure in kPa, without copying the map.
     *
     * <p>The simulation needs these every step to work out how far the body has moved from its
     * untouched state, so the defensive copy {@link #getInitialGases()} makes would be an
     * allocation per body per second for nothing.
     */
    public double getInitialGas(GasType gas) {
        Double value = this.initialGases.get(gas);
        return value == null ? 0.0D : value;
    }

    /** Total starting surface pressure in kPa: the sum of the starting partial pressures. */
    public double getInitialPressure() {
        double total = 0.0D;
        for (Double partial : this.initialGases.values()) {
            if (partial != null) {
                total += partial;
            }
        }
        return total;
    }
}
