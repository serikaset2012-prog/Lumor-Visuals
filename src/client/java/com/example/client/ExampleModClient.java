package com.example;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;

/**
 * Lumora (Minecraft 26.3, Fabric).
 * Меню: Right Shift. Клавиши функций: Настройки > Управление > Lumora.
 * GPS: команда /gps X Z  и  /gps off
 */
public class ExampleModClient implements ClientModInitializer {

    enum Feature {
        OPTIMIZATION("Оптимизация"),
        LIGHT("Фулбрайт"),
        COSMETICS("Косметика"),
        GPS("GPS"),
        ARMOR("HUD брони");

        final String label;
        boolean on;
        KeyMapping key;

        Feature(String label) {
            this.label = label;
        }
    }

    static KeyMapping menuKey;

    static boolean gpsSet;
    static int gpsX, gpsZ;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("lumora", "main"));

        menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.lumora.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, cat));

        for (Feature f : Feature.values()) {
            f.key = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                    "key.lumora." + f.name().toLowerCase(), InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), cat));
        }

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menuKey.consumeClick()) {
                mc.gui.setScreen(new LumoraScreen());
            }
            for (Feature f : Feature.values()) {
                while (f.key.consumeClick()) {
                    toggle(mc, f);
                }
            }
            if (Feature.LIGHT.on && mc.player != null) {
                MobEffectInstance cur = mc.player.getEffect(MobEffects.NIGHT_VISION);
                if (cur == null || cur.getDuration() < 220) {
                    mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false));
                }
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
                dispatcher.register(ClientCommands.literal("gps")
                        .then(ClientCommands.argument("x", IntegerArgumentType.integer())
                                .then(ClientCommands.argument("z", IntegerArgumentType.integer())
                                        .executes(ctx -> {
                                            gpsX = IntegerArgumentType.getInteger(ctx, "x");
                                            gpsZ = IntegerArgumentType.getInteger(ctx, "z");
                                            gpsSet = true;
                                            Feature.GPS.on = true;
                                            ctx.getSource().sendFeedback(Component.literal("GPS: " + gpsX + " " + gpsZ));
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("off").executes(ctx -> {
                            gpsSet = false;
                            ctx.getSource().sendFeedback(Component.literal("GPS выключен"));
                            return 1;
                        }))));

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("lumora", "hud"), ExampleModClient::renderHud);
    }

    static void toggle(Minecraft mc, Feature f) {
        f.on = !f.on;
        if (f == Feature.LIGHT && !f.on && mc.player != null) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
        }
        if (f == Feature.OPTIMIZATION) {
            setOptimization(mc, f.on);
        }
    }

    // Простая оптимизация: меньше дальность прорисовки и симуляции.
    static int oldRender = -1;
    static int oldSim = -1;

    static void setOptimization(Minecraft mc, boolean on) {
        if (on) {
            oldRender = mc.options.renderDistance().get();
            oldSim = mc.options.simulationDistance().get();
            mc.options.renderDistance().set(Math.min(oldRender, 8));
            mc.options.simulationDistance().set(Math.min(oldSim, 6));
        } else if (oldRender > 0) {
            mc.options.renderDistance().set(oldRender);
            mc.options.simulationDistance().set(oldSim);
        }
    }

    static void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        int y = 4;

        if (Feature.COSMETICS.on) {
            g.text(mc.font, "Lumora | " + mc.getFps() + " FPS", 4, y, 0xFF9BE7FF, true);
            y += 12;
        }

        if (Feature.GPS.on && gpsSet) {
            double dx = gpsX + 0.5 - mc.player.getX();
            double dz = gpsZ + 0.5 - mc.player.getZ();
            int dist = (int) Math.sqrt(dx * dx + dz * dz);
            float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float rel = Mth.wrapDegrees(targetYaw - mc.player.getYRot());
            int idx = Math.floorMod(Math.round(rel / 45f), 8);
            String[] arrows = {"^", "^>", ">", "v>", "v", "<v", "<", "<^"};
            g.text(mc.font, "GPS " + arrows[idx] + " " + dist + " m (" + gpsX + ", " + gpsZ + ")",
                    4, y, 0xFFFFD36B, true);
            y += 12;
        }

        if (Feature.ARMOR.on) {
            EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            String[] names = {"Helmet", "Chest", "Legs", "Boots"};
            for (int i = 0; i < slots.length; i++) {
                ItemStack s = mc.player.getItemBySlot(slots[i]);
                if (s.isEmpty() || !s.isDamageableItem()) {
                    continue;
                }
                int max = s.getMaxDamage();
                int pct = (max - s.getDamageValue()) * 100 / max;
                int color = pct > 50 ? 0xFF55FF55 : (pct > 25 ? 0xFFFFFF55 : 0xFFFF5555);
                g.text(mc.font, names[i] + ": " + pct + "%", 4, y, color, true);
                y += 12;
            }
        }
    }

    static class LumoraScreen extends Screen {
        LumoraScreen() {
            super(Component.literal("Lumora"));
        }

        static Component label(Feature f) {
            return Component.literal(f.label + ": " + (f.on ? "ВКЛ" : "ВЫКЛ"));
        }

        @Override
        protected void init() {
            int w = 200;
            int x = this.width / 2 - w / 2;
            int y = this.height / 2 - 60;
            for (Feature f : Feature.values()) {
                this.addRenderableWidget(Button.builder(label(f), b -> {
                    toggle(this.minecraft, f);
                    b.setMessage(label(f));
                }).bounds(x, y, w, 20).build());
                y += 24;
            }
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            super.extractRenderState(graphics, mouseX, mouseY, delta);
            graphics.text(this.font, "Lumora", this.width / 2 - 20, this.height / 2 - 85, 0xFFFFFFFF, true);
        }
    }
}
