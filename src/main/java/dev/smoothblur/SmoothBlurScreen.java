package dev.smoothblur;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Compact, mouse-driven single page. GUI is drawn after world rendering, so it remains crisp. */
public final class SmoothBlurScreen extends Screen {
    private final Screen parent;
    private int scroll;
    private boolean draggingIntensity, draggingSmoothness;
    private static final int ROW = 34;
    public SmoothBlurScreen(Screen parent) { super(Text.literal("SmoothBlur")); this.parent = parent; }

    @Override public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        int left = width / 2 - 155, top = 28;
        ctx.fill(left, top, left + 310, height - 22, 0xF20D111B);
        ctx.fill(left, top, left + 310, top + 58, 0xFF151C2A);
        ctx.drawText(textRenderer, Text.literal("smoothblur."), left + 16, top + 11, 0xFFEAF2FF, false);
        ctx.drawText(textRenderer, Text.literal("ADVANCED MOTION ENGINE"), left + 17, top + 31, 0xFF7F9BBC, false);
        boolean supported = !Compatibility.isVulkanModPresent();
        String status = !SmoothBlurClient.SETTINGS.enabled ? "● OFF" : supported ? "● ACTIVE" : "● FALLBACK";
        ctx.drawText(textRenderer, Text.literal(status), left + 222, top + 22,
                SmoothBlurClient.SETTINGS.enabled && supported ? 0xFF65D6A1 : 0xFF8993A3, false);
        int y = top + 70 - scroll;
        row(ctx,left,y++,"Motion Blur",SmoothBlurClient.SETTINGS.enabled ? "ON" : "OFF");
        row(ctx,left,y++,"Rendering Mode",modeName());
        slider(ctx,left,y++,"Intensity",SmoothBlurClient.SETTINGS.intensity);
        slider(ctx,left,y++,"Smoothness",SmoothBlurClient.SETTINGS.smoothness);
        y += 1;
        ctx.drawText(textRenderer, Text.literal("INTELLIGENCE & PROTECTION"), left + 16, top + 70 + 4 * ROW + 7 - scroll, 0xFF80AFFF, false);
        row(ctx,left,y++,"Smart Adaptive Blur",on(SmoothBlurClient.SETTINGS.smartAdaptive));
        row(ctx,left,y++,"HUD Protection",on(SmoothBlurClient.SETTINGS.hudProtection));
        row(ctx,left,y++,"Mobile Optimization",on(SmoothBlurClient.SETTINGS.mobileOptimization));
        int footer = height - 38;
        ctx.drawText(textRenderer, Text.literal("SmoothBlur 1.0.0 · Fabric Edition"), left + 14, footer, 0xFF9AA9BA, false);
        ctx.drawText(textRenderer, Text.literal("ESC  CLOSE"), left + 232, footer, 0xFF71849A, false);
        super.render(ctx, mouseX, mouseY, delta);
    }
    private static String on(boolean b) { return b ? "ON" : "OFF"; }
    private static String modeName() { return switch (SmoothBlurClient.SETTINGS.mode) {
        case VELOCITY -> "Velocity-Based"; case FRAME_BLENDING -> "Frame Blending";
        case HYBRID -> "Hybrid"; case AUTO_HYBRID -> "Auto Hybrid";
    }; }
    private void row(DrawContext c,int x,int n,String label,String value) {
        int y=28+70+n*ROW-scroll;
        c.fill(x+10,y,x+300,y+28,0xFF1B2330);
        c.drawText(textRenderer,Text.literal(label),x+18,y+10,0xFFE0E8F2,false);
        c.drawText(textRenderer,Text.literal(value+"  ›"),x+236,y+10,0xFF83B9FF,false);
    }
    private void slider(DrawContext c,int x,int n,String label,int value) {
        int y=28+70+n*ROW-scroll;
        c.fill(x+10,y,x+300,y+28,0xFF1B2330);
        c.drawText(textRenderer,Text.literal(label+"  "+value+"%"),x+18,y+3,0xFFE0E8F2,false);
        c.fill(x+18,y+21,x+285,y+24,0xFF394657);
        c.fill(x+18,y+21,x+18+(int)(267*value/100.0),y+24,0xFF62A9FF);
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button!=0) return super.mouseClicked(mx,my,button);
        int left=width/2-155, col=(int)((my-28+scroll-70)/ROW);
        int rowY=28+70+col*ROW-scroll;
        if(mx>=left+10&&mx<=left+300&&my>=rowY&&my<=rowY+28) {
            switch(col) {
                case 0 -> SmoothBlurClient.SETTINGS.enabled=!SmoothBlurClient.SETTINGS.enabled;
                case 1 -> SmoothBlurClient.SETTINGS.mode=BlurSettings.Mode.values()[(SmoothBlurClient.SETTINGS.mode.ordinal()+1)%4];
                case 2 -> { draggingIntensity=true; setSlider(mx,left,2); }
                case 3 -> { draggingSmoothness=true; setSlider(mx,left,3); }
                case 5 -> SmoothBlurClient.SETTINGS.smartAdaptive=!SmoothBlurClient.SETTINGS.smartAdaptive;
                case 6 -> SmoothBlurClient.SETTINGS.hudProtection=!SmoothBlurClient.SETTINGS.hudProtection;
                case 7 -> SmoothBlurClient.SETTINGS.mobileOptimization=!SmoothBlurClient.SETTINGS.mobileOptimization;
                default -> { return super.mouseClicked(mx,my,button); }
            }
            SmoothBlurClient.SETTINGS.save(); return true;
        }
        return super.mouseClicked(mx,my,button);
    }
    private void setSlider(double mx,int left,int row) {
        int v=(int)Math.round(Math.max(0,Math.min(1,(mx-(left+18))/267.0))*100);
        if(row==2) SmoothBlurClient.SETTINGS.intensity=v; else SmoothBlurClient.SETTINGS.smoothness=v;
        SmoothBlurClient.SETTINGS.save();
    }
    @Override public boolean mouseDragged(double mx,double my,int button,double dx,double dy) {
        if(button==0&&(draggingIntensity||draggingSmoothness)){setSlider(mx,width/2-155,draggingIntensity?2:3);return true;}
        return super.mouseDragged(mx,my,button,dx,dy);
    }
    @Override public boolean mouseReleased(double mx,double my,int button) {
        draggingIntensity=draggingSmoothness=false; return super.mouseReleased(mx,my,button);
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical) {
        scroll=Math.max(0,Math.min(85,scroll-(int)(vertical*18))); return true;
    }
    @Override public void close() { client.setScreen(parent); }
}
