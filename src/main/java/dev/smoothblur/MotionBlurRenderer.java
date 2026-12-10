package dev.smoothblur;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.io.IOException;

/** Temporal blend through Minecraft's native post-effect pipeline. */
public final class MotionBlurRenderer {
    private static final MinecraftClient CLIENT = MinecraftClient.getInstance();
    private static final Identifier EFFECT_ID = Identifier.of("smoothblur", "shaders/post/motion_blur.json");
    private static PostEffectProcessor effect;
    private static boolean failed, disposed, historyValid, pendingLate;
    private static float pendingOpacity, previousYaw, previousPitch, fps = 60.0f;
    private static Vec3d previousPosition;
    private static long previousFrameNanos;
    private static int targetWidth = -1, targetHeight = -1;

    private MotionBlurRenderer() {}

    public static void initialize() {
        WorldRenderEvents.LAST.register(MotionBlurRenderer::onWorldLast);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> dispose());
    }

    private static void onWorldLast(WorldRenderContext context) {
        if (failed || disposed) return;
        BlurSettings settings = SmoothBlurClient.SETTINGS;
        boolean guiOpen = CLIENT.currentScreen != null;
        if (!settings.enabled || CLIENT.world == null || (guiOpen && settings.hudProtection)) {
            resetHistory();
            return;
        }

        float alpha = calculateOpacity(context.camera().getYaw(), context.camera().getPitch(), context.camera().getPos());
        if (settings.hudProtection) {
            pendingLate = false;
            runEffect(alpha);
        } else {
            pendingOpacity = alpha;
            pendingLate = true;
        }
    }

    /** The opt-out path deliberately includes HUD and open screens in the history. */
    public static void renderLate() {
        if (!pendingLate) return;
        pendingLate = false;
        if (!failed && !disposed && CLIENT.world != null && SmoothBlurClient.SETTINGS.enabled) {
            runEffect(pendingOpacity);
        }
    }

    private static float calculateOpacity(float yaw, float pitch, Vec3d position) {
        long now = System.nanoTime();
        if (previousFrameNanos != 0L) {
            double seconds = Math.max(0.001, (now - previousFrameNanos) / 1_000_000_000.0);
            fps += ((float)(1.0 / seconds) - fps) * 0.08f;
        }
        previousFrameNanos = now;

        double motion = 0.0;
        if (previousPosition != null) {
            float yawDelta = Math.abs(MathHelper.wrapDegrees(yaw - previousYaw));
            float pitchDelta = Math.abs(pitch - previousPitch);
            motion = Math.min(1.0, (yawDelta + pitchDelta) * 0.035
                    + previousPosition.distanceTo(position) * 0.65);
        }
        previousYaw = yaw;
        previousPitch = pitch;
        previousPosition = position;

        BlurSettings settings = SmoothBlurClient.SETTINGS;
        float intensity = settings.intensity / 100.0f;
        float smoothness = 0.25f + settings.smoothness / 100.0f * 0.75f;
        float velocity = (float) motion;
        float alpha = switch (settings.mode) {
            case VELOCITY -> intensity * 0.36f * smoothness * velocity;
            case FRAME_BLENDING -> intensity * 0.24f * smoothness;
            case HYBRID -> intensity * smoothness * (0.11f + velocity * 0.22f);
            case AUTO_HYBRID -> intensity * smoothness * (0.11f + velocity * 0.22f);
        };
        if (settings.mode == BlurSettings.Mode.AUTO_HYBRID && settings.smartAdaptive && fps < 55.0f) {
            alpha *= Math.max(0.45f, fps / 55.0f);
        }
        if (settings.mobileOptimization) alpha *= 0.82f;
        return Math.max(0.0f, Math.min(0.32f, alpha));
    }

    private static void runEffect(float alpha) {
        try {
            ensureEffect();
            // Prime after entry, GUI pauses, and resizes without sampling stale history.
            effect.setUniforms("Blend", historyValid ? alpha : 0.0f);
            effect.render(0.0f);
            historyValid = true;
        } catch (IOException | RuntimeException | LinkageError ex) {
            failed = true;
            pendingLate = false;
            SmoothBlurClient.LOG.error(
                    "SmoothBlur post-effect failed on the active renderer; disabling the effect safely", ex);
            closeEffect();
        }
    }

    private static void ensureEffect() throws IOException {
        int width = CLIENT.getWindow().getFramebufferWidth();
        int height = CLIENT.getWindow().getFramebufferHeight();
        if (effect == null) {
            effect = new PostEffectProcessor(CLIENT.getTextureManager(), CLIENT.getResourceManager(),
                    CLIENT.getFramebuffer(), EFFECT_ID);
            targetWidth = width;
            targetHeight = height;
            historyValid = false;
        } else if (width != targetWidth || height != targetHeight) {
            effect.setupDimensions(width, height);
            targetWidth = width;
            targetHeight = height;
            historyValid = false;
        }
    }

    private static void resetHistory() {
        historyValid = false;
        previousPosition = null;
        pendingLate = false;
    }

    private static void closeEffect() {
        if (effect != null) {
            try {
                effect.close();
            } catch (RuntimeException ex) {
                SmoothBlurClient.LOG.warn("Could not dispose SmoothBlur post-effect cleanly", ex);
            }
            effect = null;
        }
        historyValid = false;
        targetWidth = targetHeight = -1;
    }

    private static void dispose() {
        if (disposed) return;
        disposed = true;
        closeEffect();
    }
}
