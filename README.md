# SmoothBlur 1.0.0

Client-side Fabric project targeting Minecraft 1.21.1 and Java 21. Press **B** to open the settings page. Configuration is stored in `config/smoothblur.json`.

## Compatibility

VulkanMod is detected by mod ID `vulkanmod`. Its Vulkan renderer replaces vanilla's OpenGL rendering path. This project does not have the supplied VulkanMod JAR (none was present in the workspace), and there is no generic Fabric API for inserting a temporal frame-history pass into VulkanMod's render graph. The implementation therefore reports this limitation instead of attempting incompatible OpenGL framebuffer calls.

The standard OpenGL path now keeps a low-resolution history framebuffer and composites a prior frame over the current view to create temporal trails. Velocity-Based scales trails with camera motion, Frame Blending uses steady frame blending, Hybrid combines them, and Auto Hybrid also reduces strength at low frame rates. HUD Protection keeps the effect before GUI drawing; when turned off, a late render hook includes the GUI in the blend. The history buffer and shader are disposed at client shutdown; if shader creation or rendering fails, the effect disables itself and logs the error.

VulkanMod is detected and the OpenGL pass is skipped. This prevents an incompatible framebuffer call from crashing VulkanMod, but means motion blur is unavailable there until VulkanMod exposes a supported post-processing integration point. Runtime visual testing is still needed, especially on Pojav devices.

## Build

Requires JDK 21 and Gradle. Run `gradle build` (or `gradlew.bat build` after generating the wrapper). The distributable should be `build/libs/SmoothBlur-1.0.0.jar`.

## Build on GitHub

The workflow at `.github/workflows/build.yml` builds on pushes, pull requests, or a manual run. Push this project to a GitHub repository, open **Actions**, and select **Build SmoothBlur**. After a successful run, download the `SmoothBlur-1.0.0` artifact from that workflow run.

