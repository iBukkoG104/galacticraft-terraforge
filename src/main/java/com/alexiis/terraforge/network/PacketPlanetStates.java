package com.alexiis.terraforge.network;

import com.alexiis.terraforge.client.ClientPlanetStates;
import com.alexiis.terraforge.planet.PlanetState;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Server to client: read-only snapshots of every terraformable body's state.
 *
 * <p>The payload covers <b>all</b> known bodies, not just the one the player is standing on,
 * because the celestial map info panel shows a planet the player is nowhere near. With three
 * bodies in v1 this is a few hundred bytes.
 *
 * <p>The states are carried as NBT so that {@link PlanetState}'s existing schema-versioned
 * serialisation is the single definition of the wire format — a client on a different build
 * degrades the same way a loaded save does, rather than desynchronising silently.
 */
public final class PacketPlanetStates implements IMessage {

    private final Map<String, PlanetState> states = new LinkedHashMap<>();

    /** Required by the network system's reflective instantiation. */
    public PacketPlanetStates() {
    }

    public PacketPlanetStates(Map<String, PlanetState> states) {
        if (states != null) {
            this.states.putAll(states);
        }
    }

    public Map<String, PlanetState> getStates() {
        return this.states;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        NBTTagCompound root = ByteBufUtils.readTag(buf);
        this.states.clear();
        if (root == null) {
            return;
        }
        NBTTagList list = root.getTagList("States", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            PlanetState state = new PlanetState();
            state.readFromNBT(entry);
            if (!state.getBodyName().isEmpty()) {
                this.states.put(state.getBodyName(), state);
            }
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (PlanetState state : this.states.values()) {
            list.appendTag(state.writeToNBT(new NBTTagCompound()));
        }
        root.setTag("States", list);
        ByteBufUtils.writeTag(buf, root);
    }

    /** Applies the snapshot to the client-side cache on the client thread. */
    public static final class Handler implements IMessageHandler<PacketPlanetStates, IMessage> {

        @Override
        public IMessage onMessage(PacketPlanetStates message, MessageContext ctx) {
            // Deliberately NOT annotated @SideOnly(Side.CLIENT): this method implements an
            // interface, and FML's side-stripping would delete the implementation on a dedicated
            // server, leaving an abstract method behind. The client-only classes referenced below
            // are resolved lazily on first execution, and this handler is registered for
            // Side.CLIENT only, so a dedicated server never reaches them.
            if (ctx.side != Side.CLIENT) {
                return null;
            }
            // Never touch client state from the network thread.
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> {
                ClientPlanetStates.accept(message.getStates());
                // The client has its own copies of Galacticraft's CelestialBody objects on a
                // dedicated server, and nothing else would ever update them. Without this the
                // player sees a breathable planet in the map and still suffocates, which is
                // exactly the failure specification section 7.2 warns about.
                com.alexiis.terraforge.galacticraft.AtmosphereApplier.applyAll(message.getStates());
            });
            return null;
        }
    }

    /** Snapshot helper: deep-copies server states so later mutation cannot leak into the packet. */
    public static Map<String, PlanetState> snapshot(Map<String, PlanetState> live) {
        Map<String, PlanetState> copies = new LinkedHashMap<>();
        List<String> keys = new ArrayList<>(live.keySet());
        for (String key : keys) {
            PlanetState state = live.get(key);
            if (state != null) {
                copies.put(key, state.copy());
            }
        }
        return copies;
    }
}
