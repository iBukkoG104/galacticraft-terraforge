package com.alexiis.terraforge.extraplanets;

import com.alexiis.terraforge.TerraForge;
import com.alexiis.terraforge.config.TerraForgeConfig;
import com.alexiis.terraforge.planet.BodyParameters;
import com.alexiis.terraforge.planet.PlanetManager;
import com.alexiis.terraforge.planet.PlanetRegistry;
import com.alexiis.terraforge.planet.PlanetSimulation;
import com.alexiis.terraforge.planet.PlanetState;
import com.mjr.extraplanets.Config;
import com.mjr.extraplanets.util.DamageSourceEP;
import net.minecraft.entity.Entity;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Makes Extra-Planets' radiation and pressure follow the simulated planet
 * (specification section 4.2, and open question 10 resolved on 2026-12-05).
 *
 * <h2>Why this class has to exist</h2>
 *
 * <p>Extra-Planets does not read Galacticraft's atmosphere. Its
 * {@code MainHandlerServer.runChecks} is a hardcoded {@code instanceof} chain over world providers;
 * for the three bodies TerraForge supports it takes the radiation amount from a
 * {@code public static int} in {@link Config} and the pressure level from a literal compiled into
 * the method — 80 for the Moon, 90 for Mars, 100 for Venus. Nothing in that path consults the
 * planet's state, so terraforming an atmosphere into existence changes neither hazard by itself.
 * That was the boundary of M2 and it is what this class closes.
 *
 * <h2>The two hazards need opposite techniques</h2>
 *
 * <p><b>Radiation is a value, so it is written.</b> The amount is re-read from the static field on
 * every player tick, so writing it takes effect immediately and per body, which is exactly the
 * granularity wanted. What is written is Extra-Planets' <i>own</i> number scaled by how far the
 * planet has come, never a number of ours: a player who has set Mars to 20% in the Extra-Planets
 * config still gets 20% on an untouched Mars, and 10% when the planet is halfway. Overriding it
 * with a figure out of {@code planets.json} would quietly throw their setting away.
 *
 * <p><b>Pressure is a literal, so the damage is cancelled instead.</b> There is no per-body value
 * to write; the only switches Extra-Planets exposes are {@code Config.PRESSURE} and
 * {@code Config.GC_PRESSURE}, both of which are global across every Galacticraft body and would
 * disable the hazard on planets TerraForge has nothing to do with. Cancelling
 * {@link DamageSourceEP#pressure} on {@link LivingAttackEvent} stays per body, needs no mixin, and
 * leaves every other world untouched.
 *
 * <h2>What is deliberately not done</h2>
 *
 * <p>The radiation write is not persisted to Extra-Planets' config file. It assigns the static
 * field, not the {@code Property} behind it, so if Extra-Planets ever saves its configuration the
 * file still holds the player's value. The flip side is that an Extra-Planets config reload
 * overwrites our write; nothing is done about that either, because {@link #apply} runs every
 * simulation step and the correct value is back within a second.
 */
public final class HazardApplier {

    /**
     * Extra-Planets' shipped radiation amount per body, captured before anything is written.
     *
     * <p>Serves as both the reference the attenuation multiplies and the value handed back on
     * shutdown. Same pattern, and the same reason, as the atmosphere baselines of M2.
     */
    private static final Map<String, Integer> BASELINES = new LinkedHashMap<>();

    /** Resolved {@link Config} field per body, so the reflective lookup happens once. */
    private static final Map<String, Field> FIELDS = new LinkedHashMap<>();

    private HazardApplier() {
    }

    /**
     * Records Extra-Planets' own radiation amount for every terraformable body.
     *
     * <p>Called in post-init, once Extra-Planets has read its configuration. The field is found by
     * name rather than referenced directly — {@code MARS_RADIATION_AMOUNT} for {@code mars} — so
     * that a body added to {@code planets.json} later has its radiation driven without a code
     * change. The naming is uniform across every planet and moon Extra-Planets defines; a body
     * whose field does not exist is logged once and then simply left alone.
     */
    public static void captureBaselines() {
        BASELINES.clear();
        FIELDS.clear();
        for (String bodyName : PlanetRegistry.getKnownBodyNames()) {
            Field field = resolveField(bodyName);
            if (field == null) {
                continue;
            }
            try {
                int shipped = field.getInt(null);
                FIELDS.put(bodyName, field);
                BASELINES.put(bodyName, shipped);
                TerraForge.LOGGER.debug("Extra-Planets radiation baseline for '{}' is {}%.",
                        bodyName, shipped);
            } catch (IllegalAccessException e) {
                TerraForge.LOGGER.warn("Could not read {} from Extra-Planets; radiation on '{}' will "
                        + "not follow the simulation.", field.getName(), bodyName, e);
            }
        }
        TerraForge.LOGGER.info("Captured Extra-Planets radiation baselines for {} bodies: {}",
                BASELINES.size(), BASELINES);
    }

    @Nullable
    private static Field resolveField(String bodyName) {
        String fieldName = bodyName.toUpperCase(java.util.Locale.ROOT) + "_RADIATION_AMOUNT";
        try {
            return Config.class.getField(fieldName);
        } catch (NoSuchFieldException e) {
            TerraForge.LOGGER.info("Extra-Planets has no {}, so radiation on '{}' is left as it is. "
                            + "This is expected for a body Extra-Planets does not know about.",
                    fieldName, bodyName);
            return null;
        }
    }

    /** Pushes one body's radiation into Extra-Planets. Does nothing on a body it has no field for. */
    public static void apply(PlanetState state) {
        if (state == null || !TerraForgeConfig.hazards.applyToExtraPlanets) {
            return;
        }
        Field field = FIELDS.get(state.getBodyName());
        Integer baseline = BASELINES.get(state.getBodyName());
        if (field == null || baseline == null) {
            return;
        }
        BodyParameters params = PlanetRegistry.getParameters(state.getBodyName());
        PlanetSimulation.Derived derived = PlanetSimulation.derive(state, params);
        // Round rather than truncate: Extra-Planets' amount is an integer percentage, and
        // truncating would turn a 1% residual radiation into none at all.
        int amount = (int) Math.round(baseline * derived.radiationAttenuation);
        try {
            if (field.getInt(null) != amount) {
                field.setInt(null, amount);
            }
        } catch (IllegalAccessException e) {
            // Logged at debug: this fires every step if it fires at all, and the capture already
            // warned about the same field at startup.
            TerraForge.LOGGER.debug("Could not write {} for '{}'.", field.getName(), state.getBodyName(), e);
        }
    }

    /**
     * The radiation percentage Extra-Planets is actually being given for a body, or -1 if
     * TerraForge is not driving it.
     *
     * <p>Exists because the attenuation on its own is misleading to read. Extra-Planets stores the
     * amount as a whole percentage and ships 5 for Mars and Venus and 3 for the Moon, so the lever
     * has only a handful of steps: an attenuation of 5% and one of 9% both come out as zero. The
     * command prints this number beside the attenuation so the difference between "almost none"
     * and "none" is visible.
     */
    public static int currentAmount(String bodyName) {
        Field field = FIELDS.get(bodyName);
        if (field == null) {
            return -1;
        }
        try {
            return field.getInt(null);
        } catch (IllegalAccessException e) {
            return -1;
        }
    }

    /** Extra-Planets' own shipped amount for a body, or -1 if it has none. */
    public static int baselineAmount(String bodyName) {
        Integer baseline = BASELINES.get(bodyName);
        return baseline == null ? -1 : baseline;
    }

    /** Hands Extra-Planets its own radiation amounts back. Called on server stop. */
    public static void restoreAll() {
        for (Map.Entry<String, Field> entry : FIELDS.entrySet()) {
            Integer baseline = BASELINES.get(entry.getKey());
            if (baseline == null) {
                continue;
            }
            try {
                entry.getValue().setInt(null, baseline);
            } catch (IllegalAccessException e) {
                TerraForge.LOGGER.warn("Could not restore {} to {}.", entry.getValue().getName(), baseline, e);
            }
        }
    }

    /**
     * Cancels Extra-Planets' pressure damage on a body whose atmosphere makes a pressure suit
     * pointless (open question 10).
     *
     * <p>{@link LivingAttackEvent} is Forge's "something is about to be damaged" event, fired
     * before any armour or resistance calculation and cancellable. Cancelling it stops this one
     * damage instance only: the Extra-Planets pressure system stays on, keeps its HUD, and keeps
     * working everywhere else, including on the same planet the moment its pressure falls back.
     */
    @SubscribeEvent
    public static void onLivingAttack(LivingAttackEvent event) {
        if (!TerraForgeConfig.hazards.cancelPressureDamage
                || event.getSource() != DamageSourceEP.pressure) {
            return;
        }
        Entity entity = event.getEntity();
        if (entity == null || entity.world == null || entity.world.isRemote) {
            return;
        }
        String bodyName = PlanetRegistry.getBodyName(entity.world.provider.getDimension());
        if (bodyName == null) {
            return;
        }
        PlanetState state = PlanetManager.getState(bodyName);
        if (state != null && PlanetSimulation.pressureSuitUnnecessary(state)) {
            event.setCanceled(true);
        }
    }
}
