package dev.smoothblur;

import net.fabricmc.loader.api.FabricLoader;

/** Backend capability detection. VulkanMod owns its Vulkan render graph; vanilla GL post effects cannot be reused there. */
public final class Compatibility {
    private Compatibility() {}
    public static boolean isVulkanModPresent() { return FabricLoader.getInstance().isModLoaded("vulkanmod"); }
    public static boolean supportsTemporalFramebuffer() { return !isVulkanModPresent(); }
    public static String renderStatus() {
        return isVulkanModPresent() ? "VulkanMod detected · blur pass unavailable" : "OpenGL temporal blur available";
    }
}
