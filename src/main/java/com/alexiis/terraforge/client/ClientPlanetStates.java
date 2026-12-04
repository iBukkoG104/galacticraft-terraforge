package com.alexiis.terraforge.client;

import com.alexiis.terraforge.planet.PlanetState;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The client's read-only mirror of the server's planet states (specification section 10).
 *
 * <p>All rendering reads from here and never from server data structures. Entries only ever arrive
 * through {@code PacketPlanetStates}, so in single player this is still a separate copy rather
 * than a shared reference — which is what keeps a logical-server mutation from appearing on the
 * client a tick early and masking a sync bug that would show up on a real server.
 */
@SideOnly(Side.CLIENT)
public final class ClientPlanetStates {

    private static Map<String, PlanetState> states = Collections.emptyMap();

    private ClientPlanetStates() {
    }

    /** Replaces the mirror wholesale with a freshly received snapshot. */
    public static void accept(Map<String, PlanetState> received) {
        Map<String, PlanetState> next = new LinkedHashMap<>();
        if (received != null) {
            next.putAll(received);
        }
        states = next;
    }

    /** Dropped on disconnect so a second world does not show the first one's planets. */
    public static void clear() {
        states = Collections.emptyMap();
    }

    @Nullable
    public static PlanetState get(String bodyName) {
        return bodyName == null ? null : states.get(bodyName.toLowerCase());
    }

    public static boolean isKnown(String bodyName) {
        return get(bodyName) != null;
    }

    public static Map<String, PlanetState> getAll() {
        return Collections.unmodifiableMap(states);
    }
}
