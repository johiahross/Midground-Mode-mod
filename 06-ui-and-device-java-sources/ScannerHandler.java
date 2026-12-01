package com.midground.midgroundmode.blueprint;

import com.midground.midgroundmode.config.MidgroundConfig;
import com.midground.midgroundmode.data.MidgroundSavedData;
import com.midground.midgroundmode.network.ScannerAnimationPayload;
import com.midground.midgroundmode.registry.ModItems;
import com.midground.midgroundmode.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;

/**
 * Runs Matter Scanner interactions on the server and refills unlocked hotbar blocks.
 */
public final class ScannerHandler {
    private static final Map<ServerPlayer, Scan> ACTIVE = new HashMap<>();
    private static final DustParticleOptions DISCOVERY_DUST = new DustParticleOptions(0x81FF32, 0.9F);

    private ScannerHandler() {
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.ABORT
                && event.getEntity().getMainHandItem().is(ModItems.SCANNER_PICK.get())) {
            event.setCanceled(true);
        }
    }

    public static void beginScan(ServerPlayer player, BlockPos pos, Vec3 hitPoint) {
        if (!canScan(player) || ACTIVE.containsKey(player)) {
            return;
        }
        ServerLevel level = player.level();
        if (!MidgroundSavedData.isMidgroundEnabled(level.getServer())) {
            player.sendOverlayMessage(Component.literal("Midground Mode is not enabled in this world.")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        if (!level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)
                || !isReachableHit(player, level, pos, hitPoint)) {
            return;
        }

        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        ACTIVE.put(player, new Scan(level, pos.immutable(), state.getBlock(), level.getServer().getTickCount()));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ScannerAnimationPayload(player.getId(), 0));
        level.playSound(null, player, ModSounds.SCANNER_OPEN.get(), SoundSource.PLAYERS, 0.85F, 1.0F);
    }

    private static boolean canScan(ServerPlayer player) {
        return player.isAlive() && player.gameMode() != GameType.SPECTATOR
                && player.getMainHandItem().is(ModItems.SCANNER_PICK.get());
    }

    private static boolean isReachableHit(ServerPlayer player, ServerLevel level, BlockPos pos, Vec3 hitPoint) {
        Vec3 eye = player.getEyePosition();
        Vec3 ray = hitPoint.subtract(eye);
        double lengthSquared = ray.lengthSqr();
        double reach = player.blockInteractionRange() + 0.05;
        if (!Double.isFinite(lengthSquared) || lengthSquared < 1.0E-8 || lengthSquared > reach * reach) {
            return false;
        }
        // Extend past the reported surface to avoid missing it due to floating-point rounding.
        Vec3 end = hitPoint.add(ray.normalize().scale(0.015625));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Scan scan = ACTIVE.get(player);
        if (scan == null) {
            return;
        }
        ServerLevel level = player.level();
        if (!canScan(player) || level != scan.level() || !MidgroundSavedData.isMidgroundEnabled(level.getServer())) {
            ACTIVE.remove(player);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new ScannerAnimationPayload(player.getId(), ScannerAnimationPayload.CANCELLED));
            return;
        }

        int age = level.getServer().getTickCount() - scan.startTick();
        if (age == ScannerAnimation.OPEN_TICKS) {
            level.playSound(null, player, ModSounds.SCANNER_SCAN.get(), SoundSource.PLAYERS, 0.85F, 1.0F);
        } else if (age == ScannerAnimation.DISCOVERY_TICK) {
            finishScan(player, scan);
        } else if (age >= ScannerAnimation.TOTAL_TICKS) {
            ACTIVE.remove(player);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getTarget() instanceof ServerPlayer scanner)
                || !(event.getEntity() instanceof ServerPlayer observer)) {
            return;
        }
        Scan scan = ACTIVE.get(scanner);
        if (scan != null && scan.level() == scanner.level()) {
            int age = scanner.level().getServer().getTickCount() - scan.startTick();
            PacketDistributor.sendToPlayer(observer, new ScannerAnimationPayload(scanner.getId(), age));
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ACTIVE.remove(player);
        }
    }

    public static void clear() {
        ACTIVE.clear();
    }

    private static void finishScan(ServerPlayer player, Scan scan) {
        ServerLevel level = scan.level();
        BlockPos pos = scan.pos();
        if (!level.hasChunkAt(pos) || !level.getBlockState(pos).is(scan.block())
                || !player.isWithinBlockInteractionRange(pos, 0.5)) {
            player.sendOverlayMessage(Component.literal("Scan interrupted.").withStyle(ChatFormatting.YELLOW));
            return;
        }
        Item item = scan.block().asItem();
        if (item == Items.AIR) {
            player.sendOverlayMessage(Component.literal("Cannot scan this block.").withStyle(ChatFormatting.YELLOW));
            return;
        }
        Component name = new ItemStack(item).getHoverName();
        if (!BuilderFilter.isEligibleToScan(item)) {
            player.sendOverlayMessage(Component.literal("Not a building blueprint: ").append(name)
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        if (BlueprintManager.isUnlockedForPlayer(player, item)) {
            player.sendOverlayMessage(Component.literal("Already scanned: ").append(name)
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        tryUnlockAndNotify(player, level, pos, item);
    }

    @SubscribeEvent
    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!MidgroundConfig.ENABLE_AUTO_REFILL.get()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (!MidgroundSavedData.isMidgroundEnabled(level.getServer())) {
            return;
        }
        if (player.gameMode() != GameType.SURVIVAL) {
            return;
        }

        Item placedItem = event.getPlacedBlock().getBlock().asItem();
        if (!(placedItem instanceof BlockItem) || placedItem == Items.AIR || !BuilderFilter.isDispensableBuilderItem(placedItem)) {
            return;
        }
        if (!BlueprintManager.isUnlockedForPlayer(player, placedItem)) {
            return;
        }

        // Only refill plain BlockItem stacks (never building wands, gadgets, bridging tools, or custom component stacks)
        final InteractionHand hand;
        final int selectedSlot = player.getInventory().getSelectedSlot();
        if (isPlainMatchingBlockStack(player.getMainHandItem(), placedItem)) {
            hand = InteractionHand.MAIN_HAND;
        } else if (isPlainMatchingBlockStack(player.getOffhandItem(), placedItem)) {
            hand = InteractionHand.OFF_HAND;
        } else {
            return;
        }

        level.getServer().execute(() -> {
            if (!player.isAlive() || player.isRemoved()) {
                return;
            }
            if (hand == InteractionHand.MAIN_HAND && player.getInventory().getSelectedSlot() != selectedSlot) {
                return;
            }
            ItemStack current = hand == InteractionHand.MAIN_HAND
                    ? player.getInventory().getItem(selectedSlot)
                    : player.getOffhandItem();

            int targetMax = Math.min(64, placedItem.getDefaultMaxStackSize());
            if (current.isEmpty()) {
                if (hand == InteractionHand.MAIN_HAND) {
                    player.getInventory().setItem(selectedSlot, new ItemStack(placedItem, targetMax));
                } else {
                    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(placedItem, targetMax));
                }
                player.inventoryMenu.broadcastChanges();
            } else if (isPlainMatchingBlockStack(current, placedItem) && current.getCount() < 16) {
                current.setCount(targetMax);
                player.inventoryMenu.broadcastChanges();
            }
        });
    }

    private static boolean isPlainMatchingBlockStack(ItemStack stack, Item placedItem) {
        return !stack.isEmpty()
                && stack.getItem() instanceof BlockItem
                && stack.getItem() == placedItem
                && stack.getComponentsPatch().isEmpty();
    }

    private static void tryUnlockAndNotify(ServerPlayer player, ServerLevel level, BlockPos pos, Item item) {
        BlueprintManager.ScanOutcome outcome = BlueprintManager.unlockWithCascadeDetailed(player, item);
        if (!outcome.newlyRecorded() && outcome.dispensableAdded() <= 0) {
            return;
        }

        Component itemName = new ItemStack(item).getHoverName();
        Component msg;
        if (outcome.dispensableAdded() > 0) {
            msg = Component.literal("Scanned: ")
                    .withStyle(ChatFormatting.AQUA)
                    .append(itemName.copy().withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" (+" + outcome.dispensableAdded() + " Blueprint"
                            + (outcome.dispensableAdded() == 1 ? "" : "s") + " Unlocked!)")
                            .withStyle(ChatFormatting.GREEN));
        } else {
            msg = Component.literal("Scanned Ingredient: ")
                    .withStyle(ChatFormatting.AQUA)
                    .append(itemName.copy().withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" (saved for future building recipes!)")
                            .withStyle(ChatFormatting.AQUA));
        }

        player.sendOverlayMessage(msg);
        level.playSound(null, pos, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7F, 1.25F);
        level.sendParticles(DISCOVERY_DUST, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                24, 0.49, 0.46, 0.49, 0.045);
    }

    private record Scan(ServerLevel level, BlockPos pos, Block block, int startTick) {
    }
}
