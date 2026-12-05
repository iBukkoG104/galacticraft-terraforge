package com.alexiis.terraforge.galacticraft;

import com.alexiis.terraforge.TerraForge;
import com.alexiis.terraforge.config.TerraForgeConfig;
import com.alexiis.terraforge.planet.BodyParameters;
import com.alexiis.terraforge.planet.GasType;
import com.alexiis.terraforge.planet.PlanetRegistry;
import com.alexiis.terraforge.planet.PlanetState;
import micdoodle8.mods.galacticraft.api.galaxies.CelestialBody;
import micdoodle8.mods.galacticraft.api.world.AtmosphereInfo;
import micdoodle8.mods.galacticraft.api.world.EnumAtmosphericGas;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Translates a {@link PlanetState} into Galacticraft's atmosphere object — the whole point of
 * milestone M2, and the only class in the mod that writes to Galacticraft's state.
 *
 * <h2>Why replacing the object is enough</h2>
 *
 * Verified against Galacticraft Legacy 4.0.7 on 2026-12-04 by reading the bytecode of
 * {@code WorldProviderSpace}, which every one of our target bodies uses:
 *
 * <pre>
 * hasBreathableAtmosphere()      -> getCelestialBody().atmosphere.isBreathable()
 * hasNoAtmosphere()              -> getCelestialBody().atmosphere.hasNoGases()
 * shouldDisablePrecipitation()   -> !getCelestialBody().atmosphere.hasPrecipitation()
 * shouldCorrodeArmor()           -> getCelestialBody().atmosphere.isCorrosive()
 * getThermalLevelModifier()      -> getCelestialBody().atmosphere.thermalLevel()
 * getWindLevel()                 -> getCelestialBody().atmosphere.windLevel()
 * getSoundVolReductionAmount()   -> from atmosphere.relativeDensity(): 20 at &lt;=0, 1, then 0.2 above 5
 * getMeteorFrequency()           -> from atmosphere.relativeDensity(): 5 at &lt;=0, else 100
 * isGasPresent(gas)              -> getCelestialBody().atmosphere.isGasPresent(gas)
 * </pre>
 *
 * Every one reads the field fresh on each call and caches nothing, and
 * {@code GCPlayerHandler.checkOxygen} — the per-tick suffocation check — goes through
 * {@code hasBreathableAtmosphere()}. So swapping the object in takes effect on the next tick,
 * with no mixin and no access transformer.
 *
 * <h2>Both sides, and why</h2>
 *
 * {@link CelestialBody} instances are <b>static singletons</b> owned by Galacticraft's registry.
 * In single player the client and the logical server share them, so one write serves both; on a
 * dedicated server the client has its own copies and must be told separately, which is what the
 * {@code PacketPlanetStates} handler does. Specification section 7.2 warns that getting this
 * wrong shows up as a player who sees a breathable planet and suffocates anyway.
 *
 * <p>Being static singletons also means they outlive the world. {@link #restoreAll()} puts the
 * originals back when a world closes, so leaving a terraformed save and opening a vanilla
 * Galacticraft one does not show Mars still breathable.
 *
 * <h2>Preserving vanilla at phase F0</h2>
 *
 * A planet nobody has touched should behave exactly as Galacticraft shipped it. Two fields have
 * no counterpart in our model and would otherwise be invented from nothing, so they are derived
 * <i>relative to the body's own starting values</i>, captured in {@link #captureBaselines()}:
 *
 * <ul>
 *   <li><b>thermalLevel</b> is the body's original level scaled by how far the temperature still
 *       is from the comfortable band, measured against how far it was at the body's base
 *       temperature. The factor is 1 at F0 — so the Moon, Mars and Venus each start with exactly
 *       the level Galacticraft gave them — and reaches 0 once the planet is temperate, which is
 *       the "thermal armour requirements relaxed" of specification section 4.4, phase F2. The
 *       Moon's original level is 0, so it keeps asking for no thermal protection at any
 *       temperature, as it does in vanilla.</li>
 *   <li><b>windLevel</b> never goes below the body's original value, and rises with pressure, so
 *       a pressurised Moon gets moving flags without Mars losing the ones it already had.</li>
 * </ul>
 *
 * <p><b>One known difference from vanilla,</b> and it is deliberate: Galacticraft gives Mars and
 * Venus an <i>empty</i> gas composition, which makes {@code hasNoAtmosphere()} true and stops
 * parachutes deploying. Mars keeps that behaviour here, because its 0.6 kPa of CO2 is below the
 * presence threshold. Venus does not: 8700 kPa of CO2 and 100 kPa of nitrogen are an atmosphere
 * by any measure, so its composition is no longer empty and parachutes work there from the start.
 */
public final class AtmosphereApplier {

    /**
     * The atmosphere each body shipped with, by body name. Stored as the original
     * {@link AtmosphereInfo} instance: its state fields are {@code private final}, and we never
     * touch its {@code composition}, so the object doubles as both the baseline to derive from
     * and the value to restore.
     */
    private static final Map<String, AtmosphereInfo> BASELINES = new LinkedHashMap<>();

    private static boolean warnedMissingBody;

    private AtmosphereApplier() {
    }

    // ------------------------------------------------------------------
    // Baselines
    // ------------------------------------------------------------------

    /**
     * Records the untouched atmosphere of every terraformable body. Must run after Galacticraft
     * has registered its bodies and before we ever write to one, which means post-init.
     */
    public static void captureBaselines() {
        for (String bodyName : PlanetRegistry.getKnownBodyNames()) {
            if (BASELINES.containsKey(bodyName)) {
                continue;
            }
            CelestialBody body = PlanetRegistry.getCelestialBody(bodyName);
            if (body == null) {
                TerraForge.LOGGER.warn("Body '{}' is configured as terraformable but Galacticraft "
                        + "has no celestial body with that name; its atmosphere cannot be "
                        + "controlled.", bodyName);
                continue;
            }
            if (body.atmosphere == null) {
                TerraForge.LOGGER.warn("Galacticraft body '{}' has no atmosphere object; skipping.",
                        bodyName);
                continue;
            }
            BASELINES.put(bodyName, body.atmosphere);
            warnOnNarrowerComposition(bodyName, body.atmosphere);
            TerraForge.LOGGER.debug("Captured baseline atmosphere for '{}': breathable={}, "
                            + "precipitation={}, corrosive={}, thermal={}, wind={}, density={}, gases={}",
                    bodyName, body.atmosphere.isBreathable(), body.atmosphere.hasPrecipitation(),
                    body.atmosphere.isCorrosive(), body.atmosphere.thermalLevel(),
                    body.atmosphere.windLevel(), body.atmosphere.relativeDensity(),
                    body.atmosphere.composition);
        }
    }

    /**
     * Warns when a body's configured starting gases cannot reproduce the composition Galacticraft
     * ships it with, because the result is a planet that silently loses a gas the moment we take
     * over its atmosphere.
     *
     * <p>This check exists because exactly that bug got written: Galacticraft adds gases through
     * {@code CelestialBody.atmosphereComponent(...)} rather than by touching the composition list,
     * so a search for list mutations found nothing and the first implementation concluded Mars and
     * Venus had no gases at all. They have {@code [CO2, ARGON, NITROGEN]} and {@code [CO2,
     * NITROGEN]}. A startup warning turns that class of mistake from invisible into obvious.
     */
    private static void warnOnNarrowerComposition(String bodyName, AtmosphereInfo baseline) {
        BodyParameters params = PlanetRegistry.getParameters(bodyName);
        if (params == null || baseline.composition.isEmpty()) {
            return;
        }
        // The composition the body would actually get at phase F0, threshold and all, rather than
        // a guess from the configured gas list: the threshold is user-editable, and raising it is
        // enough on its own to drop a gas Galacticraft ships.
        List<EnumAtmosphericGas> ours = compositionOf(PlanetState.initial(params));
        List<EnumAtmosphericGas> missing = new ArrayList<>();
        for (EnumAtmosphericGas shipped : baseline.composition) {
            if (!ours.contains(shipped)) {
                missing.add(shipped);
            }
        }
        if (!missing.isEmpty()) {
            TerraForge.LOGGER.warn("Galacticraft lists {} in the atmosphere of '{}', but at its "
                            + "starting values TerraForge produces {}, losing {}. Galacticraft uses "
                            + "gas presence for parachute deployment and for whether an Oxygen "
                            + "Collector works. Give those gases a starting pressure in "
                            + "config/terraforge/planets.json, even a trace, or lower "
                            + "atmosphere.gasPresenceKpa (currently {}).",
                    baseline.composition, bodyName, ours.isEmpty() ? "nothing" : ours, missing,
                    TerraForgeConfig.atmosphere.gasPresenceKpa);
        }
    }

    /** Puts every body back the way Galacticraft shipped it. */
    public static void restoreAll() {
        for (Map.Entry<String, AtmosphereInfo> entry : BASELINES.entrySet()) {
            CelestialBody body = PlanetRegistry.getCelestialBody(entry.getKey());
            if (body != null) {
                body.setAtmosphere(entry.getValue());
            }
        }
        TerraForge.LOGGER.debug("Restored the original atmosphere of {} body/bodies.",
                BASELINES.size());
    }

    // ------------------------------------------------------------------
    // Applying
    // ------------------------------------------------------------------

    public static void applyAll(Map<String, PlanetState> states) {
        if (states == null) {
            return;
        }
        for (PlanetState state : states.values()) {
            apply(state);
        }
    }

    /**
     * Writes one body's simulated state into Galacticraft. Cheap enough to call every simulation
     * tick: it allocates one {@link AtmosphereInfo} and walks eight gases.
     */
    public static void apply(PlanetState state) {
        if (state == null || !TerraForgeConfig.atmosphere.applyToGalacticraft) {
            return;
        }
        String bodyName = state.getBodyName();
        CelestialBody body = PlanetRegistry.getCelestialBody(bodyName);
        if (body == null) {
            if (!warnedMissingBody) {
                warnedMissingBody = true;
                TerraForge.LOGGER.warn("No Galacticraft body named '{}'; its simulated state will "
                        + "not affect the game. This is logged once.", bodyName);
            }
            return;
        }
        AtmosphereInfo baseline = BASELINES.get(bodyName);
        if (baseline == null) {
            // A body whose baseline was never captured: capture it now rather than lose the
            // original, otherwise restoreAll() would have nothing to put back.
            baseline = body.atmosphere;
            if (baseline == null) {
                return;
            }
            BASELINES.put(bodyName, baseline);
        }
        body.setAtmosphere(build(state, baseline));
    }

    /** The current atmosphere Galacticraft holds for a body, for the debug command. */
    @Nullable
    public static AtmosphereInfo current(String bodyName) {
        CelestialBody body = PlanetRegistry.getCelestialBody(bodyName);
        return body == null ? null : body.atmosphere;
    }

    @Nullable
    public static AtmosphereInfo baseline(String bodyName) {
        return bodyName == null ? null : BASELINES.get(bodyName.toLowerCase());
    }

    // ------------------------------------------------------------------
    // Field derivation
    // ------------------------------------------------------------------

    private static AtmosphereInfo build(PlanetState state, AtmosphereInfo baseline) {
        TerraForgeConfig.Atmosphere config = TerraForgeConfig.atmosphere;
        double oneAtmosphere = Math.max(1.0D, config.oneAtmosphereKpa);
        double pressure = state.getPressure();

        // Passed explicitly rather than left null: AtmosphereInfo.isBreathable() falls back to
        // "oxygen present and no CO2" when the field is null, which would call a planet with
        // 0.6 kPa of CO2 unbreathable however good the rest of the air is. Our own rule, from
        // specification section 4.2, is a CO2 ceiling rather than a ban.
        Boolean breathable = state.isBreathable();

        boolean corrosive = state.getGas(GasType.SO2) >= config.corrosiveSulphurDioxideKpa;

        float density = (float) (pressure / oneAtmosphere);

        float wind = (float) Math.max(baseline.windLevel(),
                Math.min(1.0D, pressure / oneAtmosphere) * config.windLevelAtOneAtmosphere);

        AtmosphereInfo info = new AtmosphereInfo(
                breathable,
                state.canPrecipitate(),
                corrosive,
                thermalLevel(state, baseline),
                wind,
                density);

        info.composition.addAll(compositionOf(state));
        return info;
    }

    /**
     * The Galacticraft gas composition a state implies: every gas with a Galacticraft counterpart
     * whose partial pressure is above zero and at or above the configured presence threshold.
     *
     * <p>SO2 and TRACE are skipped because {@code EnumAtmosphericGas} has nothing for them.
     * Writing them is impossible and pretending otherwise would lose the data silently.
     */
    /**
     * The Galacticraft gas list for a state.
     *
     * <h2>Why oxygen is held back until the air is actually breathable</h2>
     *
     * <p>Galacticraft's {@code OxygenUtil.noAtmosphericCombustion} is
     * {@code !isGasPresent(OXYGEN) && !hasBreathableAtmosphere()}, and both Galacticraft and
     * Extra-Planets use it as the gate for drawing their heads-up displays. So the first drop of
     * oxygen we put in the composition makes it false, and Extra-Planets' render tick returns
     * immediately: the oxygen, pressure <b>and</b> radiation bars all vanish at once. The damage
     * does not vanish with them, because the oxygen damage is judged on
     * {@code hasBreathableAtmosphere()} — still false while carbon dioxide is above 1 kPa — and
     * Extra-Planets' pressure and radiation damage never look at the atmosphere at all. The
     * player is left dying with no instruments, which was reported from a real session on a Mars
     * carrying 21 kPa of oxygen and 56 kPa of carbon dioxide.
     *
     * <p>Galacticraft is not wrong here: that flag is about <i>combustion</i>, and a planet with
     * oxygen in its air genuinely does support fire. The mistake is reusing it as "the player
     * needs no instruments", which no Galacticraft planet could ever expose because none of them
     * has oxygen present without being fully breathable. A terraformed planet spends hours in
     * exactly that state.
     *
     * <p>So by default oxygen enters the composition only once the atmosphere is breathable, which
     * makes the bars disappear at the moment they stop being needed instead of hours early. The
     * price is that an Oxygen Collector on a partly oxygenated planet keeps using its leaf-fed
     * mode rather than the flat atmospheric rate — it still works, and by then the planet has
     * vegetation. Set {@code atmosphere.oxygenOnlyWhenBreathable} to false for Galacticraft's
     * literal reading. Once TerraForge draws its own HUD in M6 this trade-off goes away.
     */
    private static List<EnumAtmosphericGas> compositionOf(PlanetState state) {
        double threshold = TerraForgeConfig.atmosphere.gasPresenceKpa;
        boolean holdBackOxygen = TerraForgeConfig.atmosphere.oxygenOnlyWhenBreathable
                && !state.isBreathable();
        List<EnumAtmosphericGas> gases = new ArrayList<>();
        for (GasType gas : GasType.values()) {
            if (!gas.hasGalacticraftEquivalent()) {
                continue;
            }
            if (gas == GasType.O2 && holdBackOxygen) {
                continue;
            }
            double partial = state.getGas(gas);
            // Both tests: a gas with no pressure is never present, and the threshold defaults to
            // zero so that "present" means "there is some of it".
            if (partial > 0.0D && partial >= threshold) {
                EnumAtmosphericGas mapped = gas.toGalacticraft();
                if (!gases.contains(mapped)) {
                    gases.add(mapped);
                }
            }
        }
        return gases;
    }

    /**
     * The body's original thermal level, faded out as the planet becomes temperate. See the class
     * comment for why this is relative rather than absolute.
     */
    private static float thermalLevel(PlanetState state, AtmosphereInfo baseline) {
        float baselineLevel = baseline.thermalLevel();
        if (baselineLevel == 0.0F) {
            // The Moon: Galacticraft asks for no thermal protection there at all. Terraforming
            // should not introduce a requirement that never existed.
            return 0.0F;
        }

        double min = TerraForgeConfig.breathability.minTemperature;
        double max = TerraForgeConfig.breathability.maxTemperature;
        double now = distanceOutside(state.getTemperature(), min, max);

        BodyParameters params = PlanetRegistry.getParameters(state.getBodyName());
        double start = params == null ? now : distanceOutside(params.getBaseTemperature(), min, max);

        if (start <= 0.0D) {
            // The body already started inside the comfortable band, so there is no span to scale
            // over: either it is still comfortable, or it has been pushed out of the band.
            return now > 0.0D ? baselineLevel : 0.0F;
        }
        // Clamped at 1 so a planet frozen below its starting point is never harsher than vanilla.
        double factor = Math.min(1.0D, now / start);
        if (factor <= 0.0D) {
            // Explicit, so a negative baseline does not produce -0.0 and print as "-0.00".
            return 0.0F;
        }
        return (float) (baselineLevel * factor);
    }

    /** How far a temperature sits outside the comfortable band, in degrees; 0 when inside it. */
    private static double distanceOutside(double celsius, double min, double max) {
        if (celsius < min) {
            return min - celsius;
        }
        if (celsius > max) {
            return celsius - max;
        }
        return 0.0D;
    }
}
