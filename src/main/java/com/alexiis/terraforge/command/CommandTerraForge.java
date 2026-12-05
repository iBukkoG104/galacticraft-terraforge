package com.alexiis.terraforge.command;

import com.alexiis.terraforge.config.TerraForgeConfig;
import com.alexiis.terraforge.extraplanets.HazardApplier;
import com.alexiis.terraforge.galacticraft.AtmosphereApplier;
import com.alexiis.terraforge.planet.BodyParameters;
import com.alexiis.terraforge.planet.GasType;
import com.alexiis.terraforge.planet.PlanetManager;
import com.alexiis.terraforge.planet.PlanetRegistry;
import micdoodle8.mods.galacticraft.api.world.AtmosphereInfo;
import com.alexiis.terraforge.planet.PlanetSimulation;
import com.alexiis.terraforge.planet.PlanetState;
import com.alexiis.terraforge.planet.TerraformPhase;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraftforge.common.DimensionManager;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Administration and debugging commands (specification section 10).
 *
 * <p>Permission level 2, so these need operator rights on a server and are available to a single
 * player in their own world. Creative mode is deliberately not the gate: it is a per-player flag
 * with no meaning on a dedicated server console, where these commands are most useful.
 */
public final class CommandTerraForge extends CommandBase {

    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "info", "atmosphere", "derived", "advance", "list", "load", "set", "gas", "phase",
            "reset", "reload", "sync");

    private static final List<String> FIELDS = Arrays.asList(
            "temperature", "magnetosphere", "core", "water", "vegetation", "irreversible");

    @Override
    public String getName() {
        return "terraforge";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/terraforge <info|atmosphere|derived|advance|list|load|set|gas|phase|reset|reload"
                + "|sync> ...";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            throw new WrongUsageException(this.getUsage(sender));
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info":
                this.info(sender, args.length > 1 ? args[1] : resolveBody(sender));
                return;
            case "list":
                this.list(sender);
                return;
            case "load":
                this.load(server, sender, args);
                return;
            case "set":
                this.set(server, sender, args);
                return;
            case "gas":
                this.gas(server, sender, args);
                return;
            case "phase":
                this.phase(server, sender, args);
                return;
            case "reset":
                this.reset(server, sender, args.length > 1 ? args[1] : resolveBody(sender));
                return;
            case "reload":
                PlanetRegistry.reload();
                reply(sender, TextFormatting.GREEN, "Reloaded planets.json. Existing worlds keep "
                        + "their saved state; use 'reset' to re-apply starting values.");
                return;
            case "sync":
                PlanetManager.broadcast();
                reply(sender, TextFormatting.GREEN, "Pushed a state snapshot to all clients.");
                return;
            case "derived":
                this.derived(sender, args.length > 1 ? args[1] : resolveBody(sender));
                break;
            case "advance":
                this.advance(server, sender, args);
                break;
            case "atmosphere":
                this.atmosphere(sender, args.length > 1 ? args[1] : null);
                return;
            default:
                throw new WrongUsageException(this.getUsage(sender));
        }
    }

    // ------------------------------------------------------------------
    // Subcommands
    // ------------------------------------------------------------------

    private void info(ICommandSender sender, @Nullable String bodyName) throws CommandException {
        PlanetState state = requireState(bodyName);

        reply(sender, TextFormatting.GOLD, "=== " + state.getBodyName() + " ===");
        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "phase %s (%s)   terraformVersion %d%s",
                state.getPhase().name(), state.getPhase().getKey(), state.getTerraformVersion(),
                state.isIrreversible() ? "   IRREVERSIBLE" : ""));
        reply(sender, TextFormatting.WHITE, String.format(Locale.ROOT,
                "pressure %.3f kPa   temperature %.2f C", state.getPressure(), state.getTemperature()));
        reply(sender, TextFormatting.WHITE, String.format(Locale.ROOT,
                "magnetosphere %.2f%%   core %.2f%%", state.getMagnetosphere(), state.getCoreActivity()));
        reply(sender, TextFormatting.WHITE, String.format(Locale.ROOT,
                "water %.2f%%   vegetation %.2f%%", state.getWaterCoverage(), state.getVegetationCoverage()));

        StringBuilder gases = new StringBuilder("gases:");
        boolean any = false;
        for (Map.Entry<GasType, Double> entry : state.getGases().entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0.0D) {
                gases.append(String.format(Locale.ROOT, " %s=%.3f", entry.getKey().getKey(), entry.getValue()));
                any = true;
            }
        }
        reply(sender, TextFormatting.WHITE, any ? gases.toString() : "gases: none");

        reply(sender, TextFormatting.GRAY, String.format(Locale.ROOT,
                "breathable %b   precipitation %b   vegetationSustainable %b   pointOfNoReturn %b",
                state.isBreathable(), state.canPrecipitate(), state.isVegetationSustainable(),
                state.meetsPointOfNoReturn()));
    }

    /**
     * Shows what Galacticraft itself currently holds for a body, beside what it shipped with.
     *
     * <p>Worth having its own subcommand: {@code info} reports our simulation, which is only half
     * the question. If a player suffocates on a planet this command calls breathable, the fault
     * is in the handover to Galacticraft, not in the model — and on a dedicated server this can
     * be run on both sides to see which one disagrees.
     */
    private void atmosphere(ICommandSender sender, @Nullable String bodyName) throws CommandException {
        PlanetState state = requireState(bodyName);
        String name = state.getBodyName();

        AtmosphereInfo now = AtmosphereApplier.current(name);
        AtmosphereInfo baseline = AtmosphereApplier.baseline(name);

        reply(sender, TextFormatting.GOLD, "=== " + name + ": Galacticraft atmosphere ===");
        if (now == null) {
            reply(sender, TextFormatting.RED, "Galacticraft has no body with this name.");
            return;
        }
        if (!TerraForgeConfig.atmosphere.applyToGalacticraft) {
            reply(sender, TextFormatting.YELLOW, "atmosphere.applyToGalacticraft is off: the "
                    + "values below are Galacticraft's own and the simulation is not driving them.");
        }
        reply(sender, TextFormatting.AQUA, describe("now     ", now));
        reply(sender, TextFormatting.GRAY, describe("shipped ", baseline));
        reply(sender, TextFormatting.WHITE, String.format(Locale.ROOT,
                "simulation says breathable %b; Galacticraft says %b",
                state.isBreathable(), now.isBreathable()));
    }

    private static String describe(String label, @Nullable AtmosphereInfo info) {
        if (info == null) {
            return label + "(not recorded)";
        }
        return String.format(Locale.ROOT,
                "%sbreathable %-5b precipitation %-5b corrosive %-5b thermal %.2f wind %.2f "
                        + "density %.4f gases %s",
                label, info.isBreathable(), info.hasPrecipitation(), info.isCorrosive(),
                info.thermalLevel(), info.windLevel(), info.relativeDensity(),
                info.composition.isEmpty() ? "none" : info.composition.toString());
    }

    private void list(ICommandSender sender) {
        reply(sender, TextFormatting.GOLD, "Terraformable bodies (from planets.json):");
        for (String name : PlanetRegistry.getKnownBodyNames()) {
            Integer dim = PlanetRegistry.getDimensionId(name);
            boolean tracked = PlanetManager.getState(name) != null;
            reply(sender, tracked ? TextFormatting.GREEN : TextFormatting.GRAY,
                    String.format(Locale.ROOT, "  %s   dimension %s   %s", name,
                            dim == null ? "unassigned" : dim.toString(),
                            tracked ? "loaded" : "not visited yet"));
        }
    }

    /**
     * Brings a body's dimension into memory so its state can be read without travelling there.
     *
     * <p>A planet's state lives in that dimension's own per-world save data (specification
     * section 11), so there is nothing to read until the dimension has been loaded at least once.
     * This is the console equivalent of visiting it. The dimension unloads again on Minecraft's
     * normal schedule once nothing keeps it alive.
     */
    private void load(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 2) {
            throw new WrongUsageException("/terraforge load <body>");
        }
        String bodyName = args[1].toLowerCase(Locale.ROOT);
        if (!PlanetRegistry.isTerraformable(bodyName)) {
            throw new CommandException("'" + bodyName + "' is not a terraformable body. "
                    + "Use '/terraforge list'.");
        }
        Integer dimension = PlanetRegistry.getDimensionId(bodyName);
        if (dimension == null) {
            throw new CommandException("'" + bodyName + "' has no dimension assigned by "
                    + "Galacticraft, so it cannot be loaded.");
        }

        if (PlanetManager.getState(bodyName) != null) {
            reply(sender, TextFormatting.GRAY, bodyName + " is already loaded.");
            this.info(sender, bodyName);
            return;
        }

        DimensionManager.initDimension(dimension);
        if (server.getWorld(dimension) == null) {
            throw new CommandException("Galacticraft dimension " + dimension + " for '" + bodyName
                    + "' refused to initialise.");
        }
        reply(sender, TextFormatting.GREEN, "Loaded dimension " + dimension + " for " + bodyName + ".");
        this.info(sender, bodyName);
    }

    private void set(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 3) {
            throw new WrongUsageException("/terraforge set <"
                    + String.join("|", FIELDS) + "> <value> [body]");
        }
        String field = args[1].toLowerCase(Locale.ROOT);
        String bodyName = args.length > 3 ? args[3] : resolveBody(sender);
        PlanetState state = requireState(bodyName);

        switch (field) {
            case "temperature":
                state.setTemperature(parseDouble(args[2]));
                break;
            case "magnetosphere":
                state.setMagnetosphere(parseDouble(args[2]));
                break;
            case "core":
                state.setCoreActivity(parseDouble(args[2]));
                break;
            case "water":
                state.setWaterCoverage(parseDouble(args[2]));
                break;
            case "vegetation":
                state.setVegetationCoverage(parseDouble(args[2]));
                break;
            case "irreversible":
                state.setIrreversible(parseBoolean(args[2]));
                break;
            default:
                throw new WrongUsageException("Unknown field '" + field + "'. Valid: "
                        + String.join(", ", FIELDS));
        }

        afterChange(server, sender, state, field + " set");
    }

    private void gas(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 3) {
            throw new WrongUsageException("/terraforge gas <o2|n2|co2|ch4|ar|h2o|so2|trace> <kPa> [body]");
        }
        GasType gas = GasType.byKey(args[1]);
        if (gas == null) {
            throw new WrongUsageException("Unknown gas '" + args[1]
                    + "'. Valid: o2, n2, co2, ch4, ar, h2o, so2, trace");
        }
        String bodyName = args.length > 3 ? args[3] : resolveBody(sender);
        PlanetState state = requireState(bodyName);

        state.setGas(gas, parseDouble(args[2]));
        afterChange(server, sender, state, gas.getKey() + " set");
    }

    private void phase(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length < 2) {
            throw new WrongUsageException("/terraforge phase <f0|f1|f2|f3|f4|f5|f6> [body]");
        }
        TerraformPhase phase = TerraformPhase.byKey(args[1]);
        if (phase == null) {
            throw new WrongUsageException("Unknown phase '" + args[1] + "'. Valid: f0 through f6");
        }
        String bodyName = args.length > 2 ? args[2] : resolveBody(sender);
        PlanetState state = requireState(bodyName);

        state.setPhase(phase);
        // A forced phase is a debugging aid, not a simulated outcome: the next simulation tick
        // re-evaluates it from the values and will move it straight back unless those values
        // support it. Say so, so the jump not sticking does not look like a bug.
        reply(sender, TextFormatting.YELLOW, "Phase forced to " + phase.name()
                + ". The next simulation tick re-evaluates it from the planet's values, so set "
                + "those too if you want it to stay.");
        afterChange(server, sender, state, "phase forced");
    }

    private void reset(MinecraftServer server, ICommandSender sender, @Nullable String bodyName)
            throws CommandException {
        PlanetState state = requireState(bodyName);
        com.alexiis.terraforge.planet.BodyParameters params =
                PlanetRegistry.getParameters(state.getBodyName());
        if (params == null) {
            throw new CommandException("No parameters in planets.json for '" + state.getBodyName() + "'");
        }

        PlanetState fresh = PlanetState.initial(params);
        state.setBodyName(fresh.getBodyName());
        for (GasType gas : GasType.values()) {
            state.setGas(gas, fresh.getGas(gas));
        }
        state.setTemperature(fresh.getTemperature());
        state.setMagnetosphere(fresh.getMagnetosphere());
        state.setCoreActivity(fresh.getCoreActivity());
        state.setWaterCoverage(fresh.getWaterCoverage());
        state.setVegetationCoverage(fresh.getVegetationCoverage());
        state.setIrreversible(false);
        state.setPhase(TerraformPhase.F0);

        afterChange(server, sender, state, "reset to starting values");
    }

    /**
     * Prints every value the simulation derives rather than stores, with the rates that will move
     * the planet on the next step.
     *
     * <p>This is the instrument the whole milestone is collaudated with. {@code info} shows where
     * a planet <i>is</i>; this shows where it is <i>going</i> and why, which is the only way to
     * tell a balance problem from a bug: a temperature that will not rise is a different fault
     * depending on whether the equilibrium is wrong, the gap is being closed too slowly, or the
     * greenhouse term is zero because the gas never arrived.
     */
    private void derived(ICommandSender sender, @Nullable String bodyName) throws CommandException {
        PlanetState state = requireState(bodyName);
        String name = state.getBodyName();
        BodyParameters params = PlanetRegistry.getParameters(name);

        reply(sender, TextFormatting.GOLD, "=== " + name + ": derived values ===");
        if (params == null) {
            reply(sender, TextFormatting.RED, "No entry in planets.json, so nothing can be derived "
                    + "and this planet will never move.");
            return;
        }
        if (!TerraForgeConfig.simulation.enableDynamics) {
            reply(sender, TextFormatting.YELLOW, "simulation.enableDynamics is off: the rates below "
                    + "are what would happen, but nothing is being applied.");
        }

        PlanetSimulation.Derived derived = PlanetSimulation.derive(state, params);
        double equilibriumGap = derived.equilibriumTemperature - state.getTemperature();

        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "temperature  %.2f C -> %.2f C  (gap %+.2f, greenhouse %+.2f, albedo %+.2f, ice %.0f%%)",
                state.getTemperature(), derived.equilibriumTemperature, equilibriumGap,
                derived.greenhouseDelta, derived.albedoDelta, derived.iceFraction * 100.0D));
        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "atmosphere   %.3f kPa, losing %.5f kPa/step  (magnetosphere %.1f%%, gravity %.2f)",
                state.getPressure(), derived.atmosphericLoss, state.getMagnetosphere(),
                params.getGravity()));
        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "biology      vegetation %.2f%% of a possible %.2f%%, making %.5f kPa O2/step "
                        + "(capacity %.5f)",
                state.getVegetationCoverage(), derived.vegetationCeiling, derived.biologicalOxygen,
                derived.oxygenCapacity));
        int epNow = HazardApplier.currentAmount(name);
        int epShipped = HazardApplier.baselineAmount(name);
        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "radiation    %.1f/100 ours; Extra-Planets at %s%% of its own %s%% (x%.2f)",
                derived.radiation,
                epNow < 0 ? "-" : Integer.toString(epNow),
                epShipped < 0 ? "-" : Integer.toString(epShipped),
                derived.radiationAttenuation));
        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "pressure     suit %s at %.3f kPa (safe band %.1f to %.1f)",
                derived.pressureSuitUnnecessary ? "NOT needed" : "needed",
                state.getPressure(), TerraForgeConfig.breathability.pressureSuitSafeKpa,
                TerraForgeConfig.breathability.pressureSuitMaxKpa));

        // The fourth clause of the point of no return is the one worth spelling out: the three
        // coverage thresholds are visible in 'info', this one is not visible anywhere else.
        reply(sender, TextFormatting.WHITE, String.format(Locale.ROOT,
                "self-sustaining: O2 capacity %.5f %s loss %.5f kPa/step -> %s",
                derived.oxygenCapacity,
                derived.oxygenCapacity > derived.atmosphericLoss ? ">" : "<=",
                derived.atmosphericLoss,
                derived.oxygenCapacity > derived.atmosphericLoss ? "yes" : "no"));
        reply(sender, TextFormatting.GRAY, String.format(Locale.ROOT,
                "phase now %s, values say %s", state.getPhase(), state.evaluatePhase()));
    }

    /**
     * Runs the simulation forward by a number of steps at once, for testing without waiting.
     *
     * <p>A terraforming run is meant to take tens of hours, which makes the dynamics almost
     * impossible to check in real time: a temperature relaxation with a thirty-minute time
     * constant looks like a stationary number. This replays the same {@code step} the tick calls,
     * the given number of times, so a balance question that would take an evening to answer takes
     * a second. Phase transitions are evaluated at the end rather than per step, so the chat is
     * not flooded with every phase a fast-forwarded planet passes through.
     */
    private void advance(MinecraftServer server, ICommandSender sender, String[] args)
            throws CommandException {
        if (args.length < 2) {
            throw new WrongUsageException("/terraforge advance <steps> [body]");
        }
        int requested = parseInt(args[1], 1, TerraForgeConfig.simulation.maxAdvanceSteps);
        String bodyName = args.length > 2 ? args[2] : resolveBody(sender);
        PlanetState state = requireState(bodyName);

        if (!TerraForgeConfig.simulation.enableDynamics) {
            throw new CommandException("simulation.enableDynamics is off, so advancing would do "
                    + "nothing. Turn it on first.");
        }
        BodyParameters params = PlanetRegistry.getParameters(state.getBodyName());
        if (params == null) {
            throw new CommandException("'" + state.getBodyName() + "' has no entry in planets.json.");
        }

        double temperatureBefore = state.getTemperature();
        double pressureBefore = state.getPressure();
        double vegetationBefore = state.getVegetationCoverage();
        double magnetosphereBefore = state.getMagnetosphere();
        TerraformPhase phaseBefore = state.getPhase();

        int applied = 0;
        for (int i = 0; i < requested; i++) {
            if (!PlanetSimulation.step(state, params)) {
                // Nothing moved, and nothing will: every later step would read the same values.
                break;
            }
            applied++;
        }

        TerraformPhase evaluated = state.evaluatePhase();
        if (evaluated != phaseBefore
                && !(evaluated.ordinal() < phaseBefore.ordinal() && state.isIrreversible())) {
            state.setPhase(evaluated);
            if (evaluated == TerraformPhase.F6) {
                state.setIrreversible(true);
            }
        }

        double seconds = applied * (double) Math.max(1, TerraForgeConfig.simulation.tickInterval) / 20.0D;
        reply(sender, TextFormatting.GOLD, String.format(Locale.ROOT,
                "=== %s: advanced %d of %d steps (%.1f minutes of simulated time) ===",
                state.getBodyName(), applied, requested, seconds / 60.0D));
        if (applied < requested) {
            reply(sender, TextFormatting.YELLOW, "Stopped early: the planet had stopped changing. "
                    + "It is at equilibrium with its current gases and machines.");
        }
        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "temperature %.2f -> %.2f C", temperatureBefore, state.getTemperature()));
        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "pressure    %.3f -> %.3f kPa", pressureBefore, state.getPressure()));
        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "vegetation  %.2f -> %.2f%%", vegetationBefore, state.getVegetationCoverage()));
        reply(sender, TextFormatting.AQUA, String.format(Locale.ROOT,
                "magnetosph. %.2f -> %.2f%%", magnetosphereBefore, state.getMagnetosphere()));
        reply(sender, phaseBefore == state.getPhase() ? TextFormatting.GRAY : TextFormatting.GREEN,
                String.format(Locale.ROOT, "phase       %s -> %s", phaseBefore, state.getPhase()));

        this.afterChange(server, sender, state, "advanced");
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private void afterChange(MinecraftServer server, ICommandSender sender, PlanetState state,
                             String what) {
        PlanetManager.markDirty(server, state.getBodyName());
        PlanetManager.broadcast();
        reply(sender, TextFormatting.GREEN, state.getBodyName() + ": " + what + ".");
    }

    private static PlanetState requireState(@Nullable String bodyName) throws CommandException {
        if (bodyName == null) {
            throw new CommandException("Not on a terraformable planet. Name one explicitly, "
                    + "for example '/terraforge info mars'. Use '/terraforge list' to see them.");
        }
        PlanetState state = PlanetManager.getState(bodyName);
        if (state == null) {
            if (PlanetRegistry.isTerraformable(bodyName)) {
                throw new CommandException("'" + bodyName + "' is terraformable but its dimension "
                        + "has not been loaded yet, so it has no state. Visit it once first.");
            }
            throw new CommandException("'" + bodyName + "' is not a terraformable body. "
                    + "Use '/terraforge list'.");
        }
        return state;
    }

    /** The body the sender is standing on, or {@code null} if that is not a terraformable one. */
    @Nullable
    private static String resolveBody(ICommandSender sender) {
        Entity entity = sender.getCommandSenderEntity();
        if (entity != null && entity.world != null) {
            return PlanetRegistry.getBodyName(entity.world.provider.getDimension());
        }
        if (sender.getEntityWorld() != null) {
            return PlanetRegistry.getBodyName(sender.getEntityWorld().provider.getDimension());
        }
        return null;
    }

    private static void reply(ICommandSender sender, TextFormatting colour, String text) {
        TextComponentString component = new TextComponentString(text);
        component.getStyle().setColor(colour);
        sender.sendMessage(component);
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender,
                                          String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, SUBCOMMANDS);
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        List<String> bodies = new ArrayList<>(PlanetRegistry.getKnownBodyNames());

        if ("set".equals(sub)) {
            if (args.length == 2) {
                return getListOfStringsMatchingLastWord(args, FIELDS);
            }
            if (args.length == 4) {
                return getListOfStringsMatchingLastWord(args, bodies);
            }
        } else if ("gas".equals(sub)) {
            if (args.length == 2) {
                List<String> keys = new ArrayList<>();
                for (GasType gas : GasType.values()) {
                    keys.add(gas.getKey());
                }
                return getListOfStringsMatchingLastWord(args, keys);
            }
            if (args.length == 4) {
                return getListOfStringsMatchingLastWord(args, bodies);
            }
        } else if ("phase".equals(sub)) {
            if (args.length == 2) {
                List<String> keys = new ArrayList<>();
                for (TerraformPhase phase : TerraformPhase.values()) {
                    keys.add(phase.getKey());
                }
                return getListOfStringsMatchingLastWord(args, keys);
            }
            if (args.length == 3) {
                return getListOfStringsMatchingLastWord(args, bodies);
            }
        } else if ("advance".equals(sub) && args.length == 3) {
            return getListOfStringsMatchingLastWord(args, bodies);
        } else if (("info".equals(sub) || "atmosphere".equals(sub) || "derived".equals(sub)
                || "reset".equals(sub) || "load".equals(sub)) && args.length == 2) {
            return getListOfStringsMatchingLastWord(args, bodies);
        }

        return java.util.Collections.emptyList();
    }
}
