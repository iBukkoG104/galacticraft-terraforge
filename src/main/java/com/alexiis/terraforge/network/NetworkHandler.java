package com.alexiis.terraforge.network;

import com.alexiis.terraforge.Tags;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/** The mod's dedicated network channel (specification section 10). */
public final class NetworkHandler {

    public static final SimpleNetworkWrapper CHANNEL =
            NetworkRegistry.INSTANCE.newSimpleChannel(Tags.MOD_ID);

    private static int nextId = 0;

    private NetworkHandler() {
    }

    public static void register() {
        CHANNEL.registerMessage(PacketPlanetStates.Handler.class, PacketPlanetStates.class,
                nextId++, Side.CLIENT);
    }

    public static void sendTo(PacketPlanetStates packet, EntityPlayerMP player) {
        CHANNEL.sendTo(packet, player);
    }

    public static void sendToAll(PacketPlanetStates packet) {
        CHANNEL.sendToAll(packet);
    }
}
