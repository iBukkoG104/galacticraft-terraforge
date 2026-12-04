package com.alexiis.terraforge.planet;

import micdoodle8.mods.galacticraft.api.world.EnumAtmosphericGas;

import javax.annotation.Nullable;

/**
 * The gases TerraForge simulates, as partial pressures in kPa.
 *
 * <p>This is deliberately <i>our own</i> enum rather than an alias for Galacticraft's
 * {@link EnumAtmosphericGas}, because the two sets do not line up. Galacticraft 4.0.7 knows
 * exactly NITROGEN, OXYGEN, CO2, WATER, METHANE, HYDROGEN, HELIUM and ARGON — it has no concept
 * of sulphur dioxide (which the Venus scenario is built around) and no catch-all trace entry.
 *
 * <p>{@link #toGalacticraft()} therefore returns {@code null} for {@link #SO2} and {@link #TRACE}.
 * Those two exist only in our model and must never be written into a Galacticraft
 * {@code AtmosphereInfo.composition} list.
 */
public enum GasType {

    O2("o2", EnumAtmosphericGas.OXYGEN),
    N2("n2", EnumAtmosphericGas.NITROGEN),
    CO2("co2", EnumAtmosphericGas.CO2),
    CH4("ch4", EnumAtmosphericGas.METHANE),
    AR("ar", EnumAtmosphericGas.ARGON),
    H2O("h2o", EnumAtmosphericGas.WATER),
    /** No Galacticraft counterpart. */
    SO2("so2", null),
    /** No Galacticraft counterpart. */
    TRACE("trace", null);

    private final String key;
    private final EnumAtmosphericGas galacticraftGas;

    GasType(String key, @Nullable EnumAtmosphericGas galacticraftGas) {
        this.key = key;
        this.galacticraftGas = galacticraftGas;
    }

    /** Stable lower-case identifier, used as the NBT tag name, config key and command argument. */
    public String getKey() {
        return this.key;
    }

    public String getUnlocalizedName() {
        return "terraforge.gas." + this.key;
    }

    /** The Galacticraft gas this maps onto, or {@code null} if Galacticraft has no equivalent. */
    @Nullable
    public EnumAtmosphericGas toGalacticraft() {
        return this.galacticraftGas;
    }

    public boolean hasGalacticraftEquivalent() {
        return this.galacticraftGas != null;
    }

    /** Case-insensitive lookup by {@link #getKey()}; {@code null} when nothing matches. */
    @Nullable
    public static GasType byKey(String key) {
        for (GasType gas : values()) {
            if (gas.key.equalsIgnoreCase(key)) {
                return gas;
            }
        }
        return null;
    }
}
