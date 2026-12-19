package com.example.autotrader;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class AutoTraderMod implements ClientModInitializer {
    public static final TradeBot BOT = new TradeBot();

    @Override
    public void onInitializeClient() {
        Config.load();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("autotrader", "main"));
        KeyBinding toggle = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autotrader.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
        KeyBinding menu = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.autotrader.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            try {
                while (toggle.wasPressed()) BOT.toggle(mc);
                while (menu.wasPressed()) {
                    if (mc.currentScreen == null) mc.setScreen(new AutoTraderScreen(null));
                }
            } catch (Throwable t) {
                t.printStackTrace();
            }
            BOT.onTick(mc);   // has its own error guard
        });
    }
}
