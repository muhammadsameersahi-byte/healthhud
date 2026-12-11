package com.example.healthhud;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.Optional;

public class HealthHudClient implements ClientModInitializer {
    public static final String MOD_ID = "healthhud";

    /** How far (in blocks) we look for another player. */
    private static final double TARGET_RANGE = 32.0;

    private enum Mode { SELF, OTHERS }
    private static Mode mode = Mode.SELF;

    private static KeyMapping toggleKey;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        // "[" key by default (can be changed in Options > Controls > Key Binds)
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.healthhud.toggle",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_LEFT_BRACKET,
                category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                mode = (mode == Mode.SELF) ? Mode.OTHERS : Mode.SELF;
                if (client.player != null) {
                    client.gui.setOverlayMessage(Component.translatable(
                            mode == Mode.SELF ? "healthhud.mode.self" : "healthhud.mode.others"), false);
                }
            }
        });

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath(MOD_ID, "health_text"),
                HealthHudClient::extract);
    }

    private static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;

        String text;
        int color;

        if (mode == Mode.SELF) {
            float hp = mc.player.getHealth();
            float max = mc.player.getMaxHealth();
            float abs = mc.player.getAbsorptionAmount();
            text = fmt(hp) + " / " + fmt(max) + (abs > 0 ? " +" + fmt(abs) : "");
            color = healthColor(hp, max);
        } else {
            Player target = findTargetPlayer(mc);
            if (target == null) {
                text = "-";
                color = 0xFFAAAAAA;
            } else {
                float hp = target.getHealth();
                float max = target.getMaxHealth();
                float abs = target.getAbsorptionAmount();
                text = target.getName().getString() + ": " + fmt(hp) + " / " + fmt(max)
                        + (abs > 0 ? " +" + fmt(abs) : "");
                color = healthColor(hp, max);
            }
        }

        int w = mc.font.width(text);
        int x = graphics.guiWidth() / 2 - w / 2;
        int y = graphics.guiHeight() / 2 + 12; // just under the crosshair
        graphics.text(mc.font, text, x, y, color, true);
    }

    /** Closest player under the crosshair, not hidden behind blocks. */
    private static Player findTargetPlayer(Minecraft mc) {
        Player me = mc.player;
        Vec3 from = me.getEyePosition();
        Vec3 look = me.getViewVector(1.0F);
        Vec3 to = from.add(look.scale(TARGET_RANGE));

        double wallDist = TARGET_RANGE;
        HitResult block = mc.level.clip(new ClipContext(
                from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me));
        if (block.getType() != HitResult.Type.MISS) {
            wallDist = block.getLocation().distanceTo(from);
        }

        Player best = null;
        double bestDist = wallDist;
        for (Player p : mc.level.players()) {
            if (p == me || p.isSpectator()) continue;
            AABB box = p.getBoundingBox().inflate(0.1);
            Optional<Vec3> hit = box.clip(from, to);
            if (hit.isPresent()) {
                double d = hit.get().distanceTo(from);
                if (d < bestDist) {
                    bestDist = d;
                    best = p;
                }
            }
        }
        return best;
    }

    private static String fmt(float v) {
        return (v == Math.floor(v)) ? String.valueOf((int) v) : String.format("%.1f", v);
    }

    private static int healthColor(float hp, float max) {
        float r = max <= 0 ? 0 : hp / max;
        if (r > 0.6F) return 0xFF55FF55;  // green
        if (r > 0.3F) return 0xFFFFFF55;  // yellow
        return 0xFFFF5555;                // red
    }
}
