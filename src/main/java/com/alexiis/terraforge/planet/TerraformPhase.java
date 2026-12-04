package com.alexiis.terraforge.planet;

/**
 * The seven terraforming phases (specification section 4.4).
 *
 * <p>A planet's phase may move back down before the point of no return is reached, so the ordinal
 * is <i>not</i> monotonic over time. {@code PlanetState.terraformVersion} is the monotonic counter
 * used for chunk catch-up.
 */
public enum TerraformPhase {

    F0("f0"),
    F1("f1"),
    F2("f2"),
    F3("f3"),
    F4("f4"),
    F5("f5"),
    F6("f6");

    private final String key;

    TerraformPhase(String key) {
        this.key = key;
    }

    public String getKey() {
        return this.key;
    }

    public String getUnlocalizedName() {
        return "terraforge.phase." + this.key;
    }

    public static TerraformPhase byOrdinal(int ordinal) {
        TerraformPhase[] values = values();
        if (ordinal < 0) {
            return F0;
        }
        return ordinal >= values.length ? values[values.length - 1] : values[ordinal];
    }

    /** Case-insensitive lookup accepting either {@code f3} or {@code F3}. */
    public static TerraformPhase byKey(String key) {
        for (TerraformPhase phase : values()) {
            if (phase.key.equalsIgnoreCase(key)) {
                return phase;
            }
        }
        return null;
    }
}
