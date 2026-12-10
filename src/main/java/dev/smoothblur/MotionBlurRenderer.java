package dev.smoothblur;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;
import java.nio.FloatBuffer;

/** Temporal frame blend for the standard OpenGL pipeline. */
public final class MotionBlurRenderer {
    private static final MinecraftClient CLIENT = MinecraftClient.getInstance();
    private static SimpleFramebuffer history;
    private static int program, vao, vbo;
    private static int sampler, opacityUniform;
    private static boolean valid, failed, disposed, late;
    private static float lateOpacity, previousYaw, previousPitch, fps = 60;
    private static Vec3d previousPos;
    private static long previousNanos;
    private MotionBlurRenderer() {}

    public static void initialize() {
        WorldRenderEvents.LAST.register(MotionBlurRenderer::onWorldLast);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> dispose());
    }

    private static void onWorldLast(WorldRenderContext context) {
        if (failed || disposed) return;
        boolean guiVisible = CLIENT.currentScreen != null;
        if (!SmoothBlurClient.SETTINGS.enabled || CLIENT.world == null
                || (guiVisible && SmoothBlurClient.SETTINGS.hudProtection) || Compatibility.isVulkanModPresent()) {
            valid = false;
            previousPos = null;
            late = false;
            return;
        }
        float alpha = opacity(context.camera().getYaw(), context.camera().getPitch(), context.camera().getPos());
        if (SmoothBlurClient.SETTINGS.hudProtection) {
            late = false;
            blend(alpha);
        } else {
            lateOpacity = alpha;
            late = true;
        }
    }

    /** Invoked after the full GUI pass when HUD protection is disabled. */
    public static void renderLate() {
        if (!late) return;
        late = false;
        if (CLIENT.world != null && SmoothBlurClient.SETTINGS.enabled
                && !Compatibility.isVulkanModPresent()) blend(lateOpacity);
    }

    private static float opacity(float yaw, float pitch, Vec3d pos) {
        long now = System.nanoTime();
        if (previousNanos != 0) {
            double dt = Math.max(.001, (now - previousNanos) / 1e9);
            fps += ((float)(1 / dt) - fps) * .08f;
        }
        previousNanos = now;
        double motion = 0;
        if (previousPos != null) {
            motion = Math.min(1, (Math.abs(MathHelper.wrapDegrees(yaw - previousYaw))
                    + Math.abs(pitch - previousPitch)) * .035 + previousPos.distanceTo(pos) * .65);
        }
        previousYaw = yaw; previousPitch = pitch; previousPos = pos;

        BlurSettings s = SmoothBlurClient.SETTINGS;
        float intensity = s.intensity / 100f;
        float smooth = .25f + s.smoothness / 100f * .75f;
        float velocity = (float) motion;
        float result = switch (s.mode) {
            case VELOCITY -> intensity * .36f * smooth * velocity;
            case FRAME_BLENDING -> intensity * .24f * smooth;
            case HYBRID, AUTO_HYBRID -> intensity * smooth * (.11f + velocity * .22f);
        };
        if (s.mode == BlurSettings.Mode.AUTO_HYBRID && s.smartAdaptive && fps < 55)
            result *= Math.max(.45f, fps / 55f);
        return Math.min(.32f, Math.max(0, result * (s.mobileOptimization ? .82f : 1)));
    }

    private static void blend(float alpha) {
        Framebuffer main = CLIENT.getFramebuffer();
        int w = main.textureWidth, h = main.textureHeight;
        if (w < 1 || h < 1) return;
        try {
            if (program == 0) createResources();
            int scale = SmoothBlurClient.SETTINGS.mobileOptimization ? 2 : 1;
            if (fps < 40) scale = Math.max(scale, 3);
            int hw = Math.max(1, w / scale), hh = Math.max(1, h / scale);
            if (history == null) history = new SimpleFramebuffer(hw, hh, false, true);
            else if (history.textureWidth != hw || history.textureHeight != hh) {
                history.resize(hw, hh, true);
                valid = false;
            }
            if (valid && alpha > .001f) drawHistory(alpha);
            copyToHistory(main, w, h, hw, hh);
            valid = true;
        } catch (RuntimeException | LinkageError ex) {
            failed = true;
            SmoothBlurClient.LOG.error("SmoothBlur graphics pass disabled; continuing without blur", ex);
        }
    }

    private static void drawHistory(float alpha) {
        int oldProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int oldVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int oldBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int oldActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        int srcRgb = GL11.glGetInteger(0x80C9), dstRgb = GL11.glGetInteger(0x80C8);
        int srcA = GL11.glGetInteger(0x80CB), dstA = GL11.glGetInteger(0x80CA);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int oldTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST); GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL20.glUseProgram(program); GL30.glBindVertexArray(vao);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, history.getColorAttachment());
            GL20.glUniform1i(sampler, 0); GL20.glUniform1f(opacityUniform, alpha);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldTexture);
            GL13.glActiveTexture(oldActive); GL30.glBindVertexArray(oldVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, oldBuffer); GL20.glUseProgram(oldProgram);
            GL14.glBlendFuncSeparate(srcRgb, dstRgb, srcA, dstA);
            toggle(GL11.GL_BLEND, blend); toggle(GL11.GL_DEPTH_TEST, depth); toggle(GL11.GL_CULL_FACE, cull);
        }
    }

    private static void copyToHistory(Framebuffer main, int w, int h, int hw, int hh) {
        int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int oldDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.fbo);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, history.fbo);
        GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, hw, hh, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
    }

    private static void createResources() {
        String vs = "#version 150 core\nin vec2 Position; in vec2 UV; out vec2 uv; void main(){uv=UV;gl_Position=vec4(Position,0,1);}";
        String fs = "#version 150 core\nuniform sampler2D PreviousFrame; uniform float Opacity; in vec2 uv; out vec4 color; void main(){color=vec4(texture(PreviousFrame,uv).rgb,Opacity);}";
        int v = compile(GL20.GL_VERTEX_SHADER, vs), f = compile(GL20.GL_FRAGMENT_SHADER, fs);
        program = GL20.glCreateProgram();
        GL20.glAttachShader(program, v); GL20.glAttachShader(program, f);
        GL20.glBindAttribLocation(program, 0, "Position"); GL20.glBindAttribLocation(program, 1, "UV");
        GL20.glLinkProgram(program); GL20.glDeleteShader(v); GL20.glDeleteShader(f);
        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE)
            throw new IllegalStateException("SmoothBlur shader link failed: " + GL20.glGetProgramInfoLog(program));
        sampler = GL20.glGetUniformLocation(program, "PreviousFrame");
        opacityUniform = GL20.glGetUniformLocation(program, "Opacity");
        vao = GL30.glGenVertexArrays(); vbo = GL15.glGenBuffers();
        GL30.glBindVertexArray(vao); GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        FloatBuffer data = BufferUtils.createFloatBuffer(16);
        data.put(new float[]{-1,-1,0,0, 1,-1,1,0, -1,1,0,1, 1,1,1,1}).flip();
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
        GL20.glEnableVertexAttribArray(0); GL20.glVertexAttribPointer(0,2,GL11.GL_FLOAT,false,16,0L);
        GL20.glEnableVertexAttribArray(1); GL20.glVertexAttribPointer(1,2,GL11.GL_FLOAT,false,16,8L);
        GL30.glBindVertexArray(0);
    }

    private static int compile(int type, String source) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, source); GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(id); GL20.glDeleteShader(id);
            throw new IllegalStateException("SmoothBlur shader compile failed: " + log);
        }
        return id;
    }
    private static void toggle(int cap, boolean enabled) {
        if (enabled) GL11.glEnable(cap); else GL11.glDisable(cap);
    }
    private static void dispose() {
        if (disposed) return;
        disposed = true;
        if (history != null) history.delete();
        if (program != 0) GL20.glDeleteProgram(program);
        if (vbo != 0) GL15.glDeleteBuffers(vbo);
        if (vao != 0) GL30.glDeleteVertexArrays(vao);
    }
}
