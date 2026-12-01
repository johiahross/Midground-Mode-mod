package com.midground.midgroundmode.client;

import com.midground.midgroundmode.MidgroundMode;
import com.midground.midgroundmode.blueprint.ScannerAnimation;
import com.midground.midgroundmode.network.ScanBlockPayload;
import com.midground.midgroundmode.network.ScannerAnimationPayload;
import com.midground.midgroundmode.registry.ModItems;
import com.midground.midgroundmode.registry.ModSounds;
import com.midground.midgroundmode.wayfinder.ActiveNavigationTarget;
import com.midground.midgroundmode.wayfinder.NavigationMath;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

public final class ClientDeviceVisuals {
    private static final Map<LivingEntity, Integer> SCANNER_START_TICKS = new WeakHashMap<>();
    private static final int WAYFINDER_WAKE_TICKS = 7;
    private static final int BEARING_FRAMES = 32;
    private static LocalPlayer wayfinderOwner;
    private static int wayfinderStartTick;

    private ClientDeviceVisuals() {
    }

    public static void registerProperties(RegisterRangeSelectItemModelPropertyEvent event) {
        event.register(Identifier.fromNamespaceAndPath(MidgroundMode.MODID, "scanner_frame"), ScannerFrame.CODEC);
        event.register(Identifier.fromNamespaceAndPath(MidgroundMode.MODID, "wayfinder_frame"), WayfinderFrame.CODEC);
    }

    public static boolean isScannerHeld(@Nullable LocalPlayer player) {
        return player != null && player.getMainHandItem().is(ModItems.SCANNER_PICK.get());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (!event.isAttack() || !isScannerHeld(player)) {
            return;
        }
        event.setSwingHand(false);
        event.setCanceled(true);
        if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && player.connection.hasChannel(ScanBlockPayload.TYPE)) {
            ClientPacketDistributor.sendToServer(new ScanBlockPayload(hit.getBlockPos(), hit.getLocation()));
        }
    }

    public static void updateScanner(ScannerAnimationPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(payload.playerId()) instanceof LivingEntity player) {
            if (payload.age() == ScannerAnimationPayload.CANCELLED) {
                SCANNER_START_TICKS.remove(player);
            } else {
                SCANNER_START_TICKS.put(player, player.tickCount - payload.age());
            }
        }
    }

    public static void wakeWayfinder(Minecraft minecraft) {
        wayfinderOwner = minecraft.player;
        if (wayfinderOwner != null) {
            wayfinderStartTick = wayfinderOwner.tickCount;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.WAYFINDER_ACTIVATE.get(), 1.0F, 0.85F));
        }
    }

    public static void clear() {
        SCANNER_START_TICKS.clear();
        wayfinderOwner = null;
    }

    private record ScannerFrame() implements RangeSelectItemModelProperty {
        private static final MapCodec<ScannerFrame> CODEC = MapCodec.unit(new ScannerFrame());

        @Override
        public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
            LivingEntity player = owner == null ? null : owner.asLivingEntity();
            if (player == null || player.getMainHandItem() != stack) {
                return 0;
            }
            Integer start = SCANNER_START_TICKS.get(player);
            if (start == null) {
                return 0;
            }
            int age = player.tickCount - start;
            if (age >= ScannerAnimation.TOTAL_TICKS) {
                SCANNER_START_TICKS.remove(player);
                return 0;
            }
            float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            return ScannerAnimation.frame(age + partialTick);
        }

        @Override
        public MapCodec<ScannerFrame> type() {
            return CODEC;
        }
    }

    private record WayfinderFrame() implements RangeSelectItemModelProperty {
        private static final MapCodec<WayfinderFrame> CODEC = MapCodec.unit(new WayfinderFrame());

        @Override
        public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            if (level == null || player == null || owner == null || owner.asLivingEntity() != player) {
                return 0;
            }
            if (player == wayfinderOwner) {
                int age = player.tickCount - wayfinderStartTick;
                if (age < 2) {
                    return 0;
                }
                if (age < WAYFINDER_WAKE_TICKS) {
                    return 1;
                }
            }
            if (!ClientNavigationState.isActive()) {
                return minecraft.screen instanceof WayfinderScreen ? 2 : 0;
            }
            ActiveNavigationTarget target = ClientNavigationState.getTarget();
            if (!target.found() || !level.dimension().identifier().equals(target.dimensionId())) {
                return 2;
            }
            float bearing = NavigationMath.relativeBearingDegrees(player.getX(), player.getZ(),
                    player.getYRot(), target.targetX() + 0.5, target.targetZ() + 0.5);
            return 3 + Math.floorMod(Math.round(bearing * BEARING_FRAMES / 360.0F), BEARING_FRAMES);
        }

        @Override
        public MapCodec<WayfinderFrame> type() {
            return CODEC;
        }
    }
}
