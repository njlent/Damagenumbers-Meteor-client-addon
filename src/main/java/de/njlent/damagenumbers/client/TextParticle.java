package de.njlent.damagenumbers.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.client.renderer.feature.phase.SimpleFeatureRenderPhase;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Style;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;

public final class TextParticle {
    private static final int FULL_BRIGHT = 0xF000F0;

    private String text = "";
    private Vec3 previousPos;
    private Vec3 pos;
    private Vec3 velocity;
    private int color = 0xFFFFFFFF;
    private int age;
    private final int lifetime;
    private final double maxSightY;

    public TextParticle(Vec3 pos, Vec3 velocity, int lifetime) {
        this.previousPos = pos;
        this.pos = pos;
        this.velocity = velocity;
        this.lifetime = lifetime;
        // Numbers start just above the entity's head, which can be inside a low ceiling. Look at the head instead.
        this.maxSightY = pos.y - 0.35;
    }

    public void setText(String text) {
        this.text = text;
    }

    public void setColor(int color) {
        this.color = color;
    }

    public boolean tick() {
        previousPos = pos;
        velocity = velocity.add(0.0, -0.03, 0.0);
        pos = pos.add(velocity);
        velocity = velocity.scale(0.99);
        age++;
        return age >= lifetime;
    }

    public void remove() {
        age = lifetime;
    }

    /** Water, glass and other see-through blocks don't count as walls. */
    public boolean isBehindWall(Level level, Vec3 cameraPos, float tickDelta) {
        Vec3 target = previousPos.lerp(pos, tickDelta);
        target = new Vec3(target.x, Math.min(target.y, maxSightY), target.z);

        return level.clip(new ClipContext(
            cameraPos,
            target,
            ClipContext.Block.VISUAL,
            ClipContext.Fluid.NONE,
            CollisionContext.empty()
        )).getType() != HitResult.Type.MISS;
    }

    public void render(
        Font font,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        Camera camera,
        CameraRenderState cameraRenderState,
        boolean improvedTransparency,
        float tickDelta
    ) {
        Vec3 cameraPos = camera.position();
        Vec3 renderPos = previousPos.lerp(pos, tickDelta).subtract(cameraPos);

        poseStack.pushPose();
        poseStack.translate(renderPos.x, renderPos.y, renderPos.z);
        poseStack.rotate(cameraRenderState.orientation);
        poseStack.scale(0.025F, -0.025F, 0.025F);

        submitText(submitNodeCollector, new Matrix4f(poseStack.last().pose()), font.width(text) / -2.0F, improvedTransparency);

        poseStack.popPose();
    }

    /**
     * Minecraft draws see-through text after water and glass, so they wouldn't tint the numbers. This submits the text
     * to a phase that is drawn before them instead.
     */
    private void submitText(SubmitNodeCollector collector, Matrix4f pose, float x, boolean improvedTransparency) {
        // With improved transparency, the text phase can't draw see-through text. The last solid phase comes closest.
        int order = improvedTransparency ? Integer.MAX_VALUE : 1;

        // See-through text has no depth, so the sky and any water behind it would be drawn over it. A normal text below
        // it adds the depth. Translucent text would become too opaque, so it only gets one if the sky requires it.
        if (improvedTransparency || ARGB.alpha(color) == 255) {
            submitText(collector, order - 1, pose, x, Font.DisplayMode.NORMAL, improvedTransparency);
        }
        submitText(collector, order, pose, x, Font.DisplayMode.SEE_THROUGH, improvedTransparency);
    }

    private void submitText(
        SubmitNodeCollector collector,
        int order,
        Matrix4f pose,
        float x,
        Font.DisplayMode displayMode,
        boolean improvedTransparency
    ) {
        SubmitNodeCollection collection = (SubmitNodeCollection) collector.order(order);
        SimpleFeatureRenderPhase phase = improvedTransparency ? collection.solid : collection.texts;

        phase.submit(new TextFeatureRenderer.Submit(pose, displayMode, FULL_BRIGHT, new TextFeatureRenderer.Content.Text(
            x,
            0.0F,
            FormattedCharSequence.forward(text, Style.EMPTY),
            false,
            color,
            0,
            0
        )));
    }
}
