package com.alexiis.terraforge.client;

import com.alexiis.terraforge.TerraForge;
import com.alexiis.terraforge.galacticraft.AtmosphereApplier;
import com.alexiis.terraforge.planet.GasType;
import com.alexiis.terraforge.planet.PlanetRegistry;
import com.alexiis.terraforge.planet.PlanetState;
import micdoodle8.mods.galacticraft.api.galaxies.CelestialBody;
import micdoodle8.mods.galacticraft.api.world.AtmosphereInfo;
import micdoodle8.mods.galacticraft.core.client.gui.screen.GuiCelestialSelection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Draws TerraForge's planet statistics into Galacticraft's celestial map, in a panel beside the
 * one Galacticraft already shows when a body is selected.
 *
 * <p><b>How it hooks in.</b> Galacticraft's {@code GuiCelestialSelection.selectedBody} is
 * {@code protected}, and the class is neither an interface nor something we can subclass usefully
 * for an instance the game already created. Rather than turn on mixins or ship an access
 * transformer for a read-only debugging panel, this reads the field reflectively once per class
 * load and caches the {@link Field}. If Galacticraft ever renames it, the panel silently stops
 * drawing and logs once — it cannot break the map itself.
 *
 * <p>Extra-Planets replaces the screen with {@code CustomCelestialSelection}, which
 * <i>extends</i> Galacticraft's class and does not shadow {@code selectedBody}, so the
 * {@code instanceof} test and the reflective read both work with or without Extra-Planets.
 *
 * <p>Drawing happens on {@link GuiScreenEvent.DrawScreenEvent.Post}, so Galacticraft has already
 * finished its own rendering and nothing of ours can disturb its layout.
 *
 * <p><b>Why the OpenGL state is rebuilt from scratch in {@link #prepareGuiState(Minecraft)}.</b>
 * The celestial map is not an ordinary 2D GUI: it sets up its own projection, multiplies its own
 * matrices and toggles depth writes to place the orbits, and it does so with raw {@code GL11}
 * calls rather than through {@link GlStateManager}. Two things follow. First, whatever projection
 * and depth state is current when our handler runs is Galacticraft's, not Minecraft's GUI
 * overlay state, so screen coordinates are not necessarily screen coordinates. Second, raw
 * {@code GL11} calls leave {@link GlStateManager}'s cached shadow of the driver state stale, so a
 * {@code GlStateManager} call that should fix something can be swallowed as a no-op because the
 * cache believes it is already in that state. Hence both: the real GUI overlay projection is
 * re-established, and every state we depend on is set twice — once raw, so the driver is right,
 * and once through {@link GlStateManager}, so its cache agrees.
 */
@SideOnly(Side.CLIENT)
public final class CelestialInfoOverlay {

    private static Field selectedBodyField;
    private static boolean reflectionFailed;
    private static boolean warnedOnce;

    /**
     * Bodies already reported by {@link #diagnoseOnce}. Bounded by the number of celestial bodies
     * the map can show, and reset only by a restart, so it cannot grow without limit.
     */
    private static final Set<String> diagnosed = new HashSet<>();

    private static final int PANEL_WIDTH = 150;
    private static final int PADDING = 5;
    private static final int LINE_HEIGHT = 10;

    private static final int COLOUR_BACKGROUND = 0xB0000000;
    private static final int COLOUR_ACCENT = 0xFF4FC3F7;
    private static final int COLOUR_TEXT = 0xDDDDDD;
    private static final int COLOUR_MUTED = 0x888888;

    @SubscribeEvent
    public void onDrawScreen(GuiScreenEvent.DrawScreenEvent.Post event) {
        GuiScreen screen = event.getGui();
        if (!(screen instanceof GuiCelestialSelection)) {
            return;
        }

        CelestialBody body = readSelectedBody((GuiCelestialSelection) screen);
        String name = body == null ? null : body.getName();
        PlanetState state = name == null ? null : ClientPlanetStates.get(name);

        diagnoseOnce(screen, name, state);

        if (body == null) {
            // No body selected yet: the player is looking at the solar system, not a planet.
            return;
        }
        if (state == null) {
            if (!PlanetRegistry.isTerraformable(name)) {
                // A body TerraForge does not simulate. Draw nothing at all, so the map of a
                // vanilla Galacticraft or Extra-Planets world looks untouched.
                return;
            }
            // Terraformable, but the client has no snapshot for it. With dimension preloading on
            // this should not happen; the placeholder makes the difference between "not ours" and
            // "ours but unknown" visible instead of looking like a broken overlay.
            this.draw(body, null);
            return;
        }
        this.draw(body, state);
    }

    private void draw(CelestialBody body, PlanetState state) {
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc.fontRenderer;

        List<String> lines = new ArrayList<>();
        if (state == null) {
            lines.add(translate("terraforge.gui.noData"));
        } else {
            lines.add(translate("terraforge.gui.phase") + ": "
                    + translate(state.getPhase().getUnlocalizedName())
                    + (state.isIrreversible() ? " (" + translate("terraforge.gui.locked") + ")" : ""));
            lines.add(translate("terraforge.gui.pressure") + ": "
                    + formatPressure(state.getPressure()));
            lines.add(translate("terraforge.gui.temperature") + ": "
                    + String.format(Locale.ROOT, "%.1f °C", state.getTemperature()));
            lines.add(translate("terraforge.gui.magnetosphere") + ": "
                    + String.format(Locale.ROOT, "%.0f%%", state.getMagnetosphere()));
            lines.add(translate("terraforge.gui.core") + ": "
                    + String.format(Locale.ROOT, "%.0f%%", state.getCoreActivity()));
            lines.add(translate("terraforge.gui.water") + ": "
                    + String.format(Locale.ROOT, "%.1f%%", state.getWaterCoverage()));
            lines.add(translate("terraforge.gui.vegetation") + ": "
                    + String.format(Locale.ROOT, "%.1f%%", state.getVegetationCoverage()));
            lines.add(translate("terraforge.gui.oxygen") + ": "
                    + formatPressure(state.getGas(GasType.O2)));
            lines.add(translate("terraforge.gui.breathable") + ": "
                    + translate(state.isBreathable() ? "terraforge.gui.yes" : "terraforge.gui.no"));

            // The one failure specification section 7.2 warns about: Galacticraft's atmosphere
            // objects are static singletons, and on a dedicated server the client holds its own
            // copies. If the client's copy is ever left behind, the player reads "breathable"
            // here and suffocates anyway. Saying so on the panel turns that into something
            // visible rather than something fatal.
            AtmosphereInfo galacticraft = AtmosphereApplier.current(body.getName());
            if (galacticraft != null && galacticraft.isBreathable() != state.isBreathable()) {
                lines.add(translate("terraforge.gui.desync"));
            }
        }

        ScaledResolution resolution = prepareGuiState(mc);

        int height = PADDING * 2 + LINE_HEIGHT * (lines.size() + 1);
        // Bottom-left: Galacticraft's own selection panel occupies the right-hand side and the
        // top-left corner, so this is the one area that is free in every view state.
        int x = PADDING;
        int y = resolution.getScaledHeight() - height - PADDING;

        Gui.drawRect(x, y, x + PANEL_WIDTH, y + height, COLOUR_BACKGROUND);
        Gui.drawRect(x, y, x + PANEL_WIDTH, y + 1, COLOUR_ACCENT);

        int textY = y + PADDING;
        font.drawStringWithShadow(translate("terraforge.gui.title") + " — " + body.getTranslatedName(),
                x + PADDING, textY, COLOUR_ACCENT & 0xFFFFFF);
        textY += LINE_HEIGHT + 2;

        for (String line : lines) {
            font.drawStringWithShadow(line, x + PADDING, textY,
                    state == null ? COLOUR_MUTED : COLOUR_TEXT);
            textY += LINE_HEIGHT;
        }

        restoreState();
    }

    /**
     * Puts OpenGL back into the state Minecraft uses for flat GUI drawing and returns the
     * resolution those coordinates are in. See the class comment for why this is necessary and
     * why each state is set both raw and through {@link GlStateManager}.
     */
    private static ScaledResolution prepareGuiState(Minecraft mc) {
        // Rebuilds the orthographic projection and the identity model-view that every vanilla GUI
        // draws in. Without it our coordinates are interpreted in the map's own projection.
        mc.entityRenderer.setupOverlayRendering();

        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GlStateManager.disableDepth();
        GL11.glDepthMask(true);
        GlStateManager.depthMask(true);

        GL11.glDisable(GL11.GL_LIGHTING);
        GlStateManager.disableLighting();

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.enableTexture2D();

        GL11.glEnable(GL11.GL_BLEND);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);

        // A leftover vertex colour would tint or erase everything drawn afterwards.
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        return new ScaledResolution(mc);
    }

    /**
     * Leaves depth testing on, as the rest of the game expects. The projection is not restored:
     * this runs at the very end of the frame and Minecraft rebuilds it at the start of the next
     * one, whereas restoring Galacticraft's would mean saving matrices we have no business
     * knowing about.
     */
    private static void restoreState() {
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GlStateManager.enableDepth();
    }

    /**
     * Logs the state of every input this panel depends on, once per body. The panel is drawn in a
     * third-party GUI from a reflectively read field, so when it does not appear there is nothing
     * to inspect: this turns "no panel" into a line in the log that says which of the three
     * possible causes it was — no selection, no client snapshot, or a body we do not simulate.
     *
     * <p>Kept at debug level now that the panel is known to work: the one time it earned its
     * keep, it took a blank panel from three plausible causes down to one in a single launch.
     */
    private static void diagnoseOnce(GuiScreen screen, String bodyName, PlanetState state) {
        if (!TerraForge.LOGGER.isDebugEnabled()) {
            return;
        }
        String key = bodyName == null ? "<none>" : bodyName.toLowerCase();
        if (!diagnosed.add(key)) {
            return;
        }
        TerraForge.LOGGER.debug("Celestial map panel: screen={}, selectedBody={}, terraformable={}, "
                        + "clientSnapshot={}, mirroredBodies={}",
                screen.getClass().getName(),
                key,
                bodyName != null && PlanetRegistry.isTerraformable(bodyName),
                state != null ? state.getPhase() : "none",
                ClientPlanetStates.getAll().keySet());
    }

    /**
     * Venus starts at roughly 9000 kPa, so a plain figure is unreadable next to Mars's 0.6.
     * Above 1000 kPa this switches to megapascals, as the specification suggests for the UI.
     */
    private static String formatPressure(double kPa) {
        if (kPa >= 1000.0D) {
            return String.format(Locale.ROOT, "%.2f MPa", kPa / 1000.0D);
        }
        return String.format(Locale.ROOT, "%.2f kPa", kPa);
    }

    private static String translate(String key) {
        return I18n.format(key);
    }

    private static CelestialBody readSelectedBody(GuiCelestialSelection gui) {
        if (reflectionFailed) {
            return null;
        }
        try {
            if (selectedBodyField == null) {
                Field field = GuiCelestialSelection.class.getDeclaredField("selectedBody");
                field.setAccessible(true);
                selectedBodyField = field;
            }
            Object value = selectedBodyField.get(gui);
            return value instanceof CelestialBody ? (CelestialBody) value : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            reflectionFailed = true;
            if (!warnedOnce) {
                warnedOnce = true;
                TerraForge.LOGGER.warn("Could not read GuiCelestialSelection.selectedBody; the "
                        + "celestial map info panel is disabled for this session. Galacticraft may "
                        + "have renamed the field.", e);
            }
            return null;
        }
    }
}
