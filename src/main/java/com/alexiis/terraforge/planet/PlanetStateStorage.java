package com.alexiis.terraforge.planet;

import com.alexiis.terraforge.TerraForge;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

import javax.annotation.Nullable;

/**
 * Persists one dimension's {@link PlanetState} (specification section 11).
 *
 * <p>Stored on the <b>per-world</b> storage, not the global one. The specification is explicit
 * about this: global storage is shared across dimensions, so every planet would overwrite the
 * others' state through the same save file.
 */
public final class PlanetStateStorage extends WorldSavedData {

    public static final String DATA_NAME = "terraforge_planet";

    private PlanetState state = new PlanetState();

    /** Required by Forge's reflective instantiation when loading from disk. */
    public PlanetStateStorage() {
        super(DATA_NAME);
    }

    public PlanetStateStorage(String name) {
        super(name);
    }

    public PlanetState getState() {
        return this.state;
    }

    public void setState(PlanetState state) {
        this.state = state == null ? new PlanetState() : state;
        this.markDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        PlanetState loaded = new PlanetState();
        loaded.readFromNBT(nbt.getCompoundTag("State"));
        this.state = loaded;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        compound.setTag("State", this.state.writeToNBT(new NBTTagCompound()));
        return compound;
    }

    /**
     * Fetches this world's storage, creating and initialising it on first visit.
     *
     * @return the storage, or {@code null} if the world is not a terraformable body
     */
    @Nullable
    public static PlanetStateStorage get(World world) {
        if (world == null || world.isRemote) {
            return null;
        }
        BodyParameters params = PlanetRegistry.getParametersForWorld(world);
        if (params == null) {
            return null;
        }

        MapStorage storage = world.getPerWorldStorage();
        PlanetStateStorage data = (PlanetStateStorage) storage.getOrLoadData(PlanetStateStorage.class, DATA_NAME);

        if (data == null) {
            data = new PlanetStateStorage(DATA_NAME);
            data.setState(PlanetState.initial(params));
            storage.setData(DATA_NAME, data);
            TerraForge.LOGGER.info("Initialised planet state for '{}' (dimension {}) at phase {}",
                    params.getBodyName(), world.provider.getDimension(), data.getState().getPhase());
        } else if (data.getState().getBodyName().isEmpty()) {
            // Loaded from a save written before the body name was recorded, or a blank tag.
            data.getState().setBodyName(params.getBodyName());
            data.markDirty();
        }

        return data;
    }

    /** Convenience accessor; {@code null} when the world is not terraformable. */
    @Nullable
    public static PlanetState getState(World world) {
        PlanetStateStorage data = get(world);
        return data == null ? null : data.getState();
    }
}
