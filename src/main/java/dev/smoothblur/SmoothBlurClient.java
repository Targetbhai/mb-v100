package dev.smoothblur;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.lwjgl.glfw.GLFW;

public final class SmoothBlurClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("SmoothBlur");
    public static BlurSettings SETTINGS;
    private static KeyBinding openKey;
    @Override public void onInitializeClient() {
        SETTINGS = BlurSettings.load();
        MotionBlurRenderer.initialize();
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.smoothblur.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "category.smoothblur"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.wasPressed()) client.setScreen(new SmoothBlurScreen(client.currentScreen));
        });
        LOG.info("SmoothBlur initialized. VulkanMod detection: {}", Compatibility.isVulkanModPresent() ? "Vulkan backend" : "standard backend");
    }
}
