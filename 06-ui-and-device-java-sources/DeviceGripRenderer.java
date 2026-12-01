package com.midground.midgroundmode.client;

import com.midground.midgroundmode.MidgroundMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.Consumer;

/** Adds the vanilla player arm at the device's grip, using the same pose as its housing. */
final class DeviceGripRenderer implements NoDataSpecialModelRenderer {
    private final boolean leftHand;
    private final boolean scanner;
    private final float side;
    private final Quaternionf forearmRotation;

    private DeviceGripRenderer(boolean leftHand, boolean scanner) {
        this.leftHand = leftHand;
        this.scanner = scanner;
        side = leftHand ? -1.0F : 1.0F;
        var forearmDirection = new Vector3f(-0.45F * side, 0.43F, -0.75F).normalize();
        forearmRotation = new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F,
                forearmDirection.x, forearmDirection.y, forearmDirection.z);
    }

    static void register(RegisterSpecialModelRendererEvent event) {
        event.register(Identifier.fromNamespaceAndPath(MidgroundMode.MODID, "device_grip"), Unbaked.CODEC);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, int overlay,
                       boolean hasFoil, int outlineColor) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || player.isInvisible()) {
            return;
        }

        pose.pushPose();
        // The first-person JSON supplies the device transform, including each scanner extension.
        float gripX = 0.5F + side * (scanner ? 0.21F : 0.25F);
        pose.translate(gripX, scanner ? 0.21F : 0.19F, scanner ? 0.68F : 0.41F);
        pose.mulPose(forearmRotation);
        // Place the end of the native 12-pixel arm at the grip instead of its shoulder pivot.
        pose.translate(side * 6.0F / 16.0F, -12.0F / 16.0F, 0.0F);

        var renderer = minecraft.getEntityRenderDispatcher().getPlayerRenderer(player);
        Identifier skin = player.getSkin().body().texturePath();
        if (leftHand) {
            renderer.renderLeftHand(pose, nodes, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE), player);
        } else {
            renderer.renderRightHand(pose, nodes, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE), player);
        }
        pose.popPose();
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        // The housing defines the item bounds. The arm exists only in first person.
    }

    private record Unbaked(boolean leftHand, boolean scanner) implements NoDataSpecialModelRenderer.Unbaked {
        private static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("left_hand", false).forGetter(Unbaked::leftHand),
                Codec.BOOL.optionalFieldOf("scanner", false).forGetter(Unbaked::scanner)
        ).apply(instance, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return CODEC;
        }

        @Override
        public DeviceGripRenderer bake(SpecialModelRenderer.BakingContext context) {
            return new DeviceGripRenderer(leftHand, scanner);
        }
    }
}
