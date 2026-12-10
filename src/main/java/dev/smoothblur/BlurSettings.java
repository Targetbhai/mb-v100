package dev.smoothblur;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;

/** User preferences persisted in config/smoothblur.json. */
public final class BlurSettings {
    public enum Mode { VELOCITY, FRAME_BLENDING, HYBRID, AUTO_HYBRID }
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public boolean enabled = true, smartAdaptive = true, hudProtection = true, mobileOptimization = true;
    public int intensity = 50, smoothness = 50;
    public Mode mode = Mode.AUTO_HYBRID;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("smoothblur.json");

    public static BlurSettings load() {
        try { if (Files.exists(FILE)) return GSON.fromJson(Files.readString(FILE), BlurSettings.class); }
        catch (Exception e) { SmoothBlurClient.LOG.error("Could not read SmoothBlur settings; using defaults", e); }
        return new BlurSettings();
    }
    public void save() {
        try { Files.createDirectories(FILE.getParent()); Files.writeString(FILE, GSON.toJson(this)); }
        catch (Exception e) { SmoothBlurClient.LOG.error("Could not save SmoothBlur settings", e); }
    }
}
