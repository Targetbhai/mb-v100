package dev.smoothblur;

import net.fabricmc.loader.api.FabricLoader;

/** Backend capability detection for Minecraft's native post-effect pipeline. */
public final class Compatibility {
    private Compatibility() {}
    public static boolean isVulkanModPresent() { return FabricLoader.getInstance().isModLoaded("vulkanmod"); }
    /** The provided VulkanMod build mixes into Minecraft's post-effect chain and pass classes. */
    public static boolean supportsNativePostEffects() { return true; }
    public static String renderStatus() {
        return isVulkanModPresent() ? "VulkanMod post-effect path" : "Native post-effect path";
    }
}
