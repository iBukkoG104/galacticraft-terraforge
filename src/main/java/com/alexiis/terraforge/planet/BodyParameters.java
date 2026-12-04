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
    private final double atmosphericLossBase;
    private final double radiationBase;
    private final int seaLevel;
    private final Map<GasType, Double> initialGases;

    public BodyParameters(String bodyName,
                          double baseTemperature,
                          double gravity,
                          double initialMagnetosphere,
                          double initialCoreActivity,
                          double atmosphericLossBase,
                          double radiationBase,
                          int seaLevel,
                          Map<GasType, Double> initialGases) {
        this.bodyName = bodyName;
        this.baseTemperature = baseTemperature;
        this.gravity = gravity;
        this.initialMagnetosphere = initialMagnetosphere;
        this.initialCoreActivity = initialCoreActivity;
        this.atmosphericLossBase = atmosphericLossBase;
        this.radiationBase = radiationBase;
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

    /** Base atmospheric loss in kPa per simulation tick before magnetosphere/heat/gravity scaling. */
    public double getAtmosphericLossBase() {
        return this.atmosphericLossBase;
    }

    public double getRadiationBase() {
        return this.radiationBase;
    }

    /** The y level water fills up to once an ocean forms (specification section 8.3). */
    public int getSeaLevel() {
        return this.seaLevel;
    }

    /** Partial pressures in kPa the body starts with. The returned map is a defensive copy. */
    public Map<GasType, Double> getInitialGases() {
        return new EnumMap<>(this.initialGases);
    }
}
