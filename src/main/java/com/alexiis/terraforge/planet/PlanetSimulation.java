package com.alexiis.terraforge.planet;

import com.alexiis.terraforge.TerraForge;
import com.alexiis.terraforge.config.TerraForgeConfig;

import javax.annotation.Nullable;

/**
 * The dynamics that move a {@link PlanetState} over time, and the derived values of
 * specification section 4.2.
 *
 * <p>Everything here is static and side-effect free except {@link #step}, which is the only place
 * the simulation mutates a state. Keeping the arithmetic separate from the state object means the
 * command that prints the derived values and the tick that applies them run exactly the same code,
 * so what the player reads is what the planet is doing.
 *
 * <h2>Why the temperature model is expressed relative to the untouched body</h2>
 *
 * <p>Specification section 4.2 gives {@code T_eq = T_base + greenhouse - albedoPenalty}, describing
 * {@code T_base} as the equilibrium temperature with no greenhouse effect. The shipped parameters
 * do not actually mean that: Venus's {@code baseTemperature} is 460 C, which <i>is</i> its
 * greenhouse-heated surface temperature — a Venus stripped of its greenhouse effect would sit far
 * below freezing. Read literally, the formula would therefore add Venus's enormous CO2 greenhouse
 * on top of a number that already contains it, and an untouched Venus would instantly run away to
 * thousands of degrees.
 *
 * <p>So the greenhouse and albedo terms are applied as <b>differences from the body's starting
 * state</b>. An untouched planet sits exactly at its {@code baseTemperature} by construction,
 * which is the F0 parity rule this project has followed since M2, and the player feels only what
 * they have changed. The two readings agree wherever {@code baseTemperature} really is the
 * greenhouse-free value; they differ only where the data says otherwise, and there the relative
 * reading is the one that matches the data.
 */
public final class PlanetSimulation {

    private PlanetSimulation() {
    }

    /**
     * Every value section 4.2 derives, for one state, computed once.
     *
     * <p>Immutable and cheap: the command prints it, the simulation uses it, and the point of no
     * return test reads two of its fields.
     */
    public static final class Derived {

        /** Warming from greenhouse gases relative to the untouched body, in degrees C. */
        public final double greenhouseDelta;
        /** Signed temperature contribution of the current albedo relative to the untouched body. */
        public final double albedoDelta;
        /** How frozen the surface is, 0 to 1. Drives the albedo term. */
        public final double iceFraction;
        /** Where the temperature is heading, in degrees C. */
        public final double equilibriumTemperature;
        /** Atmosphere lost per simulation step, in kPa. Already capped by what is removable. */
        public final double atmosphericLoss;
        /** Surface radiation on our own 0-100 scale. */
        public final double radiation;
        /**
         * Radiation now as a fraction of radiation on the untouched body, 0 to 1. This, not
         * {@link #radiation}, is what Extra-Planets is driven with.
         */
        public final double radiationAttenuation;
        /** Net oxygen the vegetation actually produces this step, in kPa. Drives the gases. */
        public final double biologicalOxygen;
        /**
         * Oxygen the biosphere is <i>capable</i> of producing per step at its current size, in kPa,
         * ignoring how much carbon dioxide happens to be in the air. This, not
         * {@link #biologicalOxygen}, is what the point of no return is judged on.
         */
        public final double oxygenCapacity;
        /** The vegetation coverage the current water and climate can support, as a percentage. */
        public final double vegetationCeiling;
        /** Whether the body's pressure is high enough that a pressure suit is pointless. */
        public final boolean pressureSuitUnnecessary;

        private Derived(double greenhouseDelta, double albedoDelta, double iceFraction,
                        double equilibriumTemperature, double atmosphericLoss, double radiation,
                        double radiationAttenuation, double biologicalOxygen,
                        double oxygenCapacity, double vegetationCeiling,
                        boolean pressureSuitUnnecessary) {
            this.greenhouseDelta = greenhouseDelta;
            this.albedoDelta = albedoDelta;
            this.iceFraction = iceFraction;
            this.equilibriumTemperature = equilibriumTemperature;
            this.atmosphericLoss = atmosphericLoss;
            this.radiation = radiation;
            this.radiationAttenuation = radiationAttenuation;
            this.biologicalOxygen = biologicalOxygen;
            this.oxygenCapacity = oxygenCapacity;
            this.vegetationCeiling = vegetationCeiling;
            this.pressureSuitUnnecessary = pressureSuitUnnecessary;
        }
    }

    /**
     * Warns if the climate coefficients make the ice-albedo feedback self-amplifying.
     *
     * <p>The loop is: cold makes ice, ice reflects sunlight, reflection makes cold. Its gain is
     * the temperature swing the ice term can produce, {@code iceAlbedoRise *
     * albedoTemperatureSensitivity}, divided by the temperature band it produces it over,
     * {@code iceFreeTemperature - iceFullyFrozenTemperature}. Below one the loop damps and the
     * planet has a single equilibrium; at or above one it is bistable, with a frozen branch and a
     * temperate branch and no stable ground between them, and a planet a degree or two above the
     * tipping point falls all the way to the frozen branch at the first disturbance.
     *
     * <p>This is a warning and not a correction because bistability is a legitimate thing to want
     * — it is what Snowball Earth is — and because silently overriding a value the author typed
     * would be worse than telling them what it will do. Called at start-up and whenever the
     * configuration is reloaded.
     */
    public static void validateConfig() {
        TerraForgeConfig.Climate climate = TerraForgeConfig.climate;
        double band = climate.iceFreeTemperature - climate.iceFullyFrozenTemperature;
        if (band <= 0.0D) {
            TerraForge.LOGGER.warn("climate.iceFreeTemperature ({}) is not above "
                            + "climate.iceFullyFrozenTemperature ({}), so the surface switches between "
                            + "fully frozen and ice free with nothing in between. Planets will flip "
                            + "temperature instead of warming.",
                    climate.iceFreeTemperature, climate.iceFullyFrozenTemperature);
            return;
        }
        double gain = climate.iceAlbedoRise * climate.albedoTemperatureSensitivity / band;
        if (gain >= 1.0D) {
            TerraForge.LOGGER.warn("The ice-albedo feedback has a gain of {} (iceAlbedoRise {} * "
                            + "albedoTemperatureSensitivity {} over a {} degree band). At or above 1 a "
                            + "planet has two stable states, frozen and temperate, and will snap "
                            + "between them rather than warming gradually: a terraformed planet can "
                            + "collapse back to frozen from any small loss of greenhouse gas. Widen "
                            + "the band between iceFullyFrozenTemperature and iceFreeTemperature, or "
                            + "lower iceAlbedoRise or albedoTemperatureSensitivity.",
                    String.format(java.util.Locale.ROOT, "%.2f", gain), climate.iceAlbedoRise,
                    climate.albedoTemperatureSensitivity,
                    String.format(java.util.Locale.ROOT, "%.1f", band));
        } else {
            TerraForge.LOGGER.info("Ice-albedo feedback gain is {}, which is stable.",
                    String.format(java.util.Locale.ROOT, "%.2f", gain));
        }
    }

    // ------------------------------------------------------------------
    // Derived values (specification section 4.2)
    // ------------------------------------------------------------------

    /**
     * Works out everything section 4.2 derives for a state. Mutates nothing.
     *
     * @param params the body's fixed parameters, or {@code null} if the body is unknown, in which
     *               case every rate comes back zero and the planet simply does not move
     */
    public static Derived derive(PlanetState state, @Nullable BodyParameters params) {
        if (params == null) {
            return new Derived(0.0D, 0.0D, 0.0D, state.getTemperature(), 0.0D, 0.0D, 1.0D,
                    0.0D, 0.0D, 0.0D, pressureSuitUnnecessary(state));
        }

        TerraForgeConfig.Climate climate = TerraForgeConfig.climate;
        double sensitivity = Math.max(0.0D, params.getGreenhouseSensitivity());

        double greenhouseNow = greenhouse(state.getGas(GasType.CO2), state.getGas(GasType.CH4), sensitivity);
        double greenhouseStart = greenhouse(params.getInitialGas(GasType.CO2),
                params.getInitialGas(GasType.CH4), sensitivity);
        double greenhouseDelta = greenhouseNow - greenhouseStart;

        double iceFraction = iceFraction(state.getTemperature());
        double albedoNow = albedo(state.getWaterCoverage(), state.getVegetationCoverage(), iceFraction);
        // The untouched body has no water and no vegetation, but it does have whatever ice its
        // starting temperature implies, so the reference must be computed the same way rather than
        // assumed to be the bare base albedo.
        double albedoStart = albedo(0.0D, 0.0D, iceFraction(params.getBaseTemperature()));
        // A higher albedo reflects more sunlight, so it cools: hence the minus sign.
        double albedoDelta = -(albedoNow - albedoStart) * climate.albedoTemperatureSensitivity;

        double equilibrium = params.getBaseTemperature() + greenhouseDelta + albedoDelta;

        double loss = atmosphericLoss(state, params);
        double attenuation = radiationAttenuation(state, params);
        double radiation = params.getRadiationBase() * radiationFactor(state.getMagnetosphere(),
                state.getPressure());
        double oxygen = biologicalOxygen(state);
        double capacity = oxygenCapacity(state);
        double ceiling = vegetationCeiling(state);

        return new Derived(greenhouseDelta, albedoDelta, iceFraction, equilibrium, loss, radiation,
                attenuation, oxygen, capacity, ceiling, pressureSuitUnnecessary(state));
    }

    /**
     * Greenhouse warming in degrees C, as specification section 4.2:
     * {@code k1 * ln(1 + CO2) + k2 * ln(1 + CH4 * factor)}, scaled by the body's sensitivity.
     *
     * <p>The logarithm is what makes the mechanic work as a game: the first kilopascal of CO2 buys
     * a lot of warmth and the hundredth buys very little, so a player cannot simply keep injecting.
     */
    private static double greenhouse(double co2Kpa, double ch4Kpa, double sensitivity) {
        TerraForgeConfig.Climate climate = TerraForgeConfig.climate;
        double fromCo2 = climate.greenhouseCarbonDioxideCoefficient * Math.log1p(Math.max(0.0D, co2Kpa));
        double fromCh4 = climate.greenhouseMethaneCoefficient
                * Math.log1p(Math.max(0.0D, ch4Kpa) * climate.methaneWarmingFactor);
        return sensitivity * (fromCo2 + fromCh4);
    }

    /**
     * Surface reflectivity, 0 to 1. Falls with water and vegetation, which are dark, and rises with
     * surface ice, which is bright (specification section 4.2).
     *
     * <p>The ice term is the dangerous one: cold makes ice, ice reflects sunlight, reflection makes
     * more cold. That runaway is real and is deliberately kept, because it is the reason a planet
     * resists the first few degrees of warming and then gives way. It is bounded only because
     * albedo is clamped and because the greenhouse term grows without an opposing feedback.
     */
    private static double albedo(double waterCoverage, double vegetationCoverage, double iceFraction) {
        TerraForgeConfig.Climate climate = TerraForgeConfig.climate;
        double value = climate.baseAlbedo
                - climate.waterAlbedoDrop * (waterCoverage / 100.0D)
                - climate.vegetationAlbedoDrop * (vegetationCoverage / 100.0D)
                + climate.iceAlbedoRise * iceFraction;
        return clamp(value, 0.0D, 1.0D);
    }

    /**
     * How frozen the surface is, 1 at or below {@code iceFullyFrozenTemperature} and 0 at or above
     * {@code iceFreeTemperature}, linear in between.
     *
     * <p>Deliberately a function of temperature alone and not of water coverage: a body can be
     * covered in frost without having an ocean, which is exactly the Moon's and Mars's situation.
     */
    private static double iceFraction(double temperature) {
        TerraForgeConfig.Climate climate = TerraForgeConfig.climate;
        double frozen = climate.iceFullyFrozenTemperature;
        double free = climate.iceFreeTemperature;
        if (free <= frozen) {
            return temperature <= frozen ? 1.0D : 0.0D;
        }
        return clamp((free - temperature) / (free - frozen), 0.0D, 1.0D);
    }

    /**
     * Atmosphere lost per step, in kPa.
     *
     * <p>Follows specification section 4.2 — less magnetosphere, more heat and less gravity all
     * raise the loss — with two deliberate changes, both of which were forced by measuring the
     * literal version in game.
     *
     * <p><b>Only the added atmosphere escapes.</b> A real body's native atmosphere is in
     * equilibrium, with outgassing replacing what is lost, so each gas is protected down to its
     * own starting partial pressure. Without this an untouched Mars strips its own native 0.6 kPa
     * of CO2 in a quarter of a minute, with nobody having touched it.
     *
     * <p><b>The rate is a fraction of that excess, not an absolute number of kilopascals.</b> See
     * {@link BodyParameters#getAtmosphericLossFraction()} for the measurement that forced this and
     * why the exponential shape is the better mechanic.
     */
    private static double atmosphericLoss(PlanetState state, BodyParameters params) {
        double gravity = params.getGravity();
        if (gravity <= 0.0D) {
            return 0.0D;
        }
        double removable = removableAtmosphere(state, params);
        if (removable <= 0.0D) {
            return 0.0D;
        }
        double divisor = Math.max(1.0D, TerraForgeConfig.atmosphericLoss.temperatureDivisor);
        double heat = 1.0D + Math.max(0.0D, state.getTemperature() / divisor);
        double shielding = 1.0D - clamp(state.getMagnetosphere(), 0.0D, 100.0D) / 100.0D;
        double rate = clamp(params.getAtmosphericLossFraction() * shielding * heat / gravity,
                0.0D, 1.0D);
        return removable * rate;
    }

    /** Total kPa above the body's own starting partial pressures, summed over every gas. */
    private static double removableAtmosphere(PlanetState state, BodyParameters params) {
        double total = 0.0D;
        for (GasType gas : GasType.values()) {
            total += Math.max(0.0D, state.getGas(gas) - params.getInitialGas(gas));
        }
        return total;
    }

    /**
     * How much of the untouched body's radiation is left, 0 to 1.
     *
     * <p>A body whose untouched atmosphere already blocks everything — Venus, with 9000 kPa — has
     * a factor of zero at F0, and a ratio of zeroes says nothing. For those bodies the atmospheric
     * term is frozen at its F0 value and the <b>magnetic</b> term alone drives the result.
     *
     * <p>The first version simply left such a body alone, which was wrong in a way that only shows
     * up at the end of a Venus run: terraforming could then never reduce its radiation, so a Venus
     * that had been scrubbed, cooled and made breathable went on irradiating the player at
     * Extra-Planets' full shipped rate — with the radiation gauge hidden, because a breathable
     * atmosphere hides it. Driving it from the magnetosphere keeps F0 parity exact (an untouched
     * Venus has no magnetosphere, so it gets Extra-Planets' own number unchanged) and gives the
     * player the lever that actually fits the story: scrubbing Venus's atmosphere is what removed
     * its shielding, so a dynamo is what has to replace it.
     */
    private static double radiationAttenuation(PlanetState state, BodyParameters params) {
        double start = radiationFactor(params.getInitialMagnetosphere(), params.getInitialPressure());
        if (start <= 0.0D) {
            return clamp(1.0D - clamp(state.getMagnetosphere(), 0.0D, 100.0D) / 100.0D, 0.0D, 1.0D);
        }
        double now = radiationFactor(state.getMagnetosphere(), state.getPressure());
        return clamp(now / start, 0.0D, 1.0D);
    }

    /** {@code (1 - magnetosphere/100) * (1 - min(1, pressure/shielding))}, per section 4.2. */
    private static double radiationFactor(double magnetosphere, double pressure) {
        double shielding = Math.max(1.0D, TerraForgeConfig.hazards.radiationShieldingKpa);
        double magnetic = 1.0D - clamp(magnetosphere, 0.0D, 100.0D) / 100.0D;
        double atmospheric = 1.0D - Math.min(1.0D, Math.max(0.0D, pressure) / shielding);
        return magnetic * atmospheric;
    }

    /** Whether the atmosphere is thick enough that a pressure suit serves no purpose. */
    public static boolean pressureSuitUnnecessary(PlanetState state) {
        double pressure = state.getPressure();
        // A band, not a floor: too much pressure is as much a reason for a suit as too little,
        // and an untouched Venus sits at 9000 kPa. See Breathability#pressureSuitMaxKpa.
        return pressure >= TerraForgeConfig.breathability.pressureSuitSafeKpa
                && pressure <= TerraForgeConfig.breathability.pressureSuitMaxKpa;
    }

    /**
     * Oxygen vegetation produces per step, in kPa, capped by the carbon dioxide available.
     *
     * <p>Zero unless the climate actually supports the vegetation. Without that condition a
     * biosphere that is dying goes on fixing carbon at full rate all the way down, which showed up
     * in testing as a frozen planet that had nonetheless stripped every last kilopascal of its own
     * carbon dioxide — removing the greenhouse gas that was its only route back.
     */
    private static double biologicalOxygen(PlanetState state) {
        if (!state.isVegetationSustainable()) {
            return 0.0D;
        }
        TerraForgeConfig.Biology biology = TerraForgeConfig.biology;
        double draw = carbonUptake(state);
        return Math.min(draw, state.getGas(GasType.CO2)) * biology.oxygenPerCarbonDioxide;
    }

    /**
     * Net carbon dioxide the vegetation takes up per step, in kPa.
     *
     * <p>Tapers to zero as the carbon dioxide approaches the level below which vegetation cannot
     * live, which is what gives the pump an equilibrium instead of a cliff. See
     * {@code biology.carbonDioxideTaperKpa}.
     */
    private static double carbonUptake(PlanetState state) {
        TerraForgeConfig.Biology biology = TerraForgeConfig.biology;
        // Keep the pump clear of the level at which vegetation dies, rather than tapering to
        // exactly that level: see Biology#carbonDioxideReserveKpa for the measurement.
        double floor = TerraForgeConfig.vegetation.minCarbonDioxide + Math.max(0.0D,
                biology.carbonDioxideReserveKpa);
        double taper = Math.max(1.0E-3D, biology.carbonDioxideTaperKpa);
        double headroom = clamp((state.getGas(GasType.CO2) - floor) / taper, 0.0D, 1.0D);
        return biology.photosynthesisKpaPerStep * (state.getVegetationCoverage() / 100.0D) * headroom;
    }

    /**
     * Oxygen the biosphere could produce per step at its current size, in kPa.
     *
     * <p>Deliberately ignores the carbon dioxide available, which {@link #biologicalOxygen} does
     * not. The two answer different questions, and conflating them made the point of no return
     * unreachable in testing. Section 4.3's fourth clause asks whether biological oxygen
     * production exceeds the atmospheric loss — whether the biosphere is big enough to replace
     * what escapes. That is a property of the biosphere's size, because carbon <i>cycles</i>: a
     * forest fixes carbon and its decay releases it again, so a mature biosphere produces oxygen
     * indefinitely without drawing its carbon dioxide down any further. Judging the clause on the
     * net drawdown instead made it a statement about the remaining carbon stock, which goes to
     * zero on every planet that succeeds — breathability caps carbon dioxide at 1 kPa — so the
     * point of no return could only ever be met in a brief window while the carbon was being
     * spent, and was missed entirely in a run that otherwise reached F5 with a 40% biosphere.
     */
    private static double oxygenCapacity(PlanetState state) {
        if (!state.isVegetationSustainable()) {
            return 0.0D;
        }
        return TerraForgeConfig.biology.photosynthesisKpaPerStep
                * (state.getVegetationCoverage() / 100.0D)
                * TerraForgeConfig.biology.oxygenPerCarbonDioxide;
    }

    /**
     * The vegetation coverage the current water supports, as a percentage.
     *
     * <p>Water is the binding constraint, per section 4.3: climate decides <i>whether</i>
     * vegetation grows at all, through {@link PlanetState#isVegetationSustainable()}, and water
     * decides how far it can spread.
     */
    private static double vegetationCeiling(PlanetState state) {
        return clamp(state.getWaterCoverage() * TerraForgeConfig.biology.vegetationPerWaterCoverage,
                0.0D, 100.0D);
    }

    // ------------------------------------------------------------------
    // The step
    // ------------------------------------------------------------------

    /**
     * Advances a state by one simulation step, which is {@code simulation.tickInterval} ticks.
     *
     * <p>The order is deliberate: temperature first, because almost everything else is gated on it;
     * then atmospheric loss, so a player cannot gain pressure within the same step that it escapes;
     * then biology, which is the only process that converts one gas into another; then the slow
     * decay of the fields a machine will later hold up. Every rate is per step rather than per
     * second, so changing {@code tickInterval} changes how often the planet is updated but not the
     * arithmetic of each update — raising it makes the planet evolve proportionally slower, which
     * is why the specification fixes it at 20.
     *
     * @return true if anything changed, so the caller can skip the sync and the save flag
     */
    public static boolean step(PlanetState state, @Nullable BodyParameters params) {
        if (params == null || !TerraForgeConfig.simulation.enableDynamics) {
            return false;
        }

        Derived derived = derive(state, params);
        boolean changed = relaxTemperature(state, derived);

        // Past the point of no return the planet holds itself together, and that has to be more
        // than a label. Specification section 4.3 says it self-sustains and that the machines can
        // be switched off; its fourth clause says biological oxygen production exceeds the
        // atmospheric loss. Taken together, an F6 planet is in balance, so the processes that
        // would pull it apart are simply not run.
        //
        // This was found by test rather than reasoned out in advance. A Mars taken to F6 then ate
        // its own greenhouse effect: the vegetation converted the carbon dioxide into oxygen,
        // exactly as section 4.3 intends, the greenhouse term collapsed from +51 C to +5, the
        // planet froze to -51 C, the vegetation died — and the phase stayed F6 because regression
        // is disabled there, leaving a dead world permanently labelled Stable. The irony is that
        // this is the success condition destroying itself: breathability requires carbon dioxide
        // below 1 kPa, so every planet that reaches F5 has thrown away the gas that warmed it.
        // Temperature still relaxes, so a finished planet responds to a Thermal Regulator and to
        // whatever methane is left; nothing else moves.
        if (!state.isIrreversible()) {
            changed |= applyAtmosphericLoss(state, params, derived);
            changed |= applyBiology(state, derived);
            changed |= decayTowardsBaseline(state, params);
        }

        return changed;
    }

    /** Moves the temperature a fraction of the way to equilibrium (specification section 4.2). */
    private static boolean relaxTemperature(PlanetState state, Derived derived) {
        double rate = clamp(TerraForgeConfig.climate.temperatureRelaxationPerStep, 0.0D, 1.0D);
        double gap = derived.equilibriumTemperature - state.getTemperature();
        // The guard is not just an optimisation: without it a planet sitting exactly at
        // equilibrium would still be reported as changed every second, and would resync and
        // re-save for ever.
        if (rate <= 0.0D || Math.abs(gap) < 1.0E-4D) {
            return false;
        }
        state.setTemperature(state.getTemperature() + gap * rate);
        return true;
    }

    /** Removes the step's atmospheric loss, taken only from each gas's excess over its F0 level. */
    private static boolean applyAtmosphericLoss(PlanetState state, BodyParameters params, Derived derived) {
        double loss = derived.atmosphericLoss;
        // An exponential decay never reaches zero, so without a floor a planet would report a
        // change, resync and re-save every second for ever over differences far below anything
        // a player could see. A thousandth of a pascal is that floor.
        if (loss <= 1.0E-6D) {
            return false;
        }
        double removable = removableAtmosphere(state, params);
        if (removable <= 0.0D) {
            return false;
        }
        double fraction = Math.min(1.0D, loss / removable);
        for (GasType gas : GasType.values()) {
            double excess = state.getGas(gas) - params.getInitialGas(gas);
            if (excess > 0.0D) {
                state.addGas(gas, -excess * fraction);
            }
        }
        return true;
    }

    /** Grows or withers the vegetation, then runs the CO2 to O2 exchange (section 4.3). */
    private static boolean applyBiology(PlanetState state, Derived derived) {
        TerraForgeConfig.Biology biology = TerraForgeConfig.biology;
        boolean changed = false;

        double coverage = state.getVegetationCoverage();
        boolean sustainable = state.isVegetationSustainable();
        if (sustainable) {
            double gap = derived.vegetationCeiling - coverage;
            if (gap > 0.0D) {
                state.setVegetationCoverage(coverage + gap * clamp(biology.growthPerStep, 0.0D, 1.0D));
                changed = true;
            }
        } else if (coverage > 0.0D) {
            state.setVegetationCoverage(Math.max(0.0D, coverage - biology.declinePerStep));
            changed = true;
        }
        if (!sustainable) {
            return changed;
        }

        // Read the coverage again: vegetation that grew this step breathes this step too.
        double draw = Math.min(carbonUptake(state), state.getGas(GasType.CO2));
        if (draw > 0.0D) {
            state.addGas(GasType.CO2, -draw);
            state.addGas(GasType.O2, draw * biology.oxygenPerCarbonDioxide);
            changed = true;
        }
        return changed;
    }

    /**
     * Lets the magnetosphere and the core settle back towards the values the body has on its own.
     *
     * <p>Nothing in M3 raises either of them except an operator command, and a planet that kept a
     * magnetosphere for free would make the Magnetic Field Generator pointless before it is even
     * built. The core slows the magnetic decay rather than generating a field, which is the
     * relationship specification section 6 describes for the Core Stimulator.
     *
     * <p>Past the point of no return both are frozen. Not freezing them was a real defect and not
     * a detail: {@code irreversible} blocks phase regression but would not have blocked this, so
     * an F6 planet's magnetosphere would have decayed to nothing, its atmospheric loss would have
     * returned to the full unshielded rate, and it would have quietly stripped itself while the
     * phase label still read F6 and the specification still promised the machines could be
     * switched off. Section 4.3 says the planet sustains itself from that point; this is part of
     * what that has to mean.
     */
    private static boolean decayTowardsBaseline(PlanetState state, BodyParameters params) {
        if (state.isIrreversible()) {
            return false;
        }
        boolean changed = false;

        double magnetosphere = state.getMagnetosphere();
        double magnetosphereFloor = params.getInitialMagnetosphere();
        if (magnetosphere > magnetosphereFloor) {
            double sustained = 1.0D - clamp(state.getCoreActivity(), 0.0D, 100.0D) / 100.0D;
            double decay = TerraForgeConfig.climate.magnetosphereDecayPerStep * sustained;
            if (decay > 0.0D) {
                state.setMagnetosphere(Math.max(magnetosphereFloor, magnetosphere - decay));
                changed = true;
            }
        }

        double core = state.getCoreActivity();
        double coreFloor = params.getInitialCoreActivity();
        if (core > coreFloor) {
            double decay = TerraForgeConfig.climate.coreActivityDecayPerStep;
            if (decay > 0.0D) {
                state.setCoreActivity(Math.max(coreFloor, core - decay));
                changed = true;
            }
        }
        return changed;
    }

    private static double clamp(double value, double min, double max) {
        return value < min ? min : (value > max ? max : value);
    }
}
