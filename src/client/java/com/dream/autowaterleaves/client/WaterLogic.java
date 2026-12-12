package com.dream.autowaterleaves.client;

import java.util.ArrayDeque;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Yeni konan yaprağı su kovasıyla suya batırır. Sunucularda düzgün çalışsın diye iş
 * birkaç tick'e bölünür (aradaki gecikme ayarlanabilir):
 *
 * 1. Yaprak yerleşir, gecikme kadar beklenir (sunucu yaprağı işlesin).
 * 2. Kova ele alınır: hotbar'daysa o slota geçilir, envanterdeyse eldeki slotla yer değiştirilir.
 * 3. Bakış yönü ayrı bir hareket paketiyle sunucuya gönderilir, sonra kova kullanılır.
 *    (Eski sürüm protokollerinde -ViaFabricPlus- kova paketi bakış yönünü taşımaz, bu yüzden şart.)
 * 4. Bakış yönü ve eldeki eşya geri alınır.
 * 5. Sunucu suyu kabul etti mi kontrol edilir, etmediyse bir kez daha denenir.
 */
public final class WaterLogic {
	private WaterLogic() {}

	private enum Phase { WAIT_PLACE, EQUIP, USE, RESTORE, VERIFY }

	private static final boolean DEBUG = Boolean.getBoolean("autowaterleaves.selftest");
	private static final ArrayDeque<BlockPos> queue = new ArrayDeque<>();

	// Şu anki iş
	private static BlockPos pos;
	private static Phase phase;
	private static int wait;
	private static int waitedForLeaf;
	private static int attempts;
	private static int bucketSlot;
	private static int selected;
	private static boolean swapped;

	public static boolean needsWater(BlockState state) {
		return state.getBlock() instanceof LeavesBlock
			&& state.hasProperty(BlockStateProperties.WATERLOGGED)
			&& !state.getValue(BlockStateProperties.WATERLOGGED);
	}

	public static void queue(BlockPos p) {
		if (!p.equals(pos) && !queue.contains(p)) queue.add(p);
	}

	public static void reset() {
		queue.clear();
		pos = null;
	}

	public static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		MultiPlayerGameMode gm = mc.gameMode;
		if (player == null || gm == null || mc.level == null || mc.getConnection() == null) {
			reset();
			return;
		}
		if (pos == null) {
			if (queue.isEmpty()) return;
			pos = queue.poll();
			phase = Phase.WAIT_PLACE;
			wait = 0;
			waitedForLeaf = 0;
			attempts = 0;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		int delay = Math.max(0, WLConfig.get().delayTicks);
		if (DEBUG) AutoWaterLeavesClient.LOGGER.info("WL {} {} state={} hand={}", phase, pos, mc.level.getBlockState(pos), player.getMainHandItem());

		switch (phase) {
			case WAIT_PLACE -> {
				if (needsWater(mc.level.getBlockState(pos))) {
					phase = Phase.EQUIP;
					wait = delay;
				} else if (++waitedForLeaf > 20) {
					pos = null; // yaprak hiç konmadı ya da zaten sulu
				}
			}
			case EQUIP -> {
				if (!needsWater(mc.level.getBlockState(pos))) { pos = null; return; }
				if (!equip(player, gm)) { pos = null; return; }
				phase = Phase.USE;
				wait = Math.max(1, delay);
			}
			case USE -> {
				if (player.getMainHandItem().is(Items.WATER_BUCKET) && needsWater(mc.level.getBlockState(pos))) {
					use(mc, player, gm);
				}
				phase = Phase.RESTORE;
				wait = Math.max(1, delay);
			}
			case RESTORE -> {
				restore(mc, player, gm);
				phase = Phase.VERIFY;
				wait = 6; // sunucunun cevabı gelsin
			}
			case VERIFY -> {
				if (!needsWater(mc.level.getBlockState(pos))) {
					message(player, "Yaprak suya batırıldı", ChatFormatting.AQUA);
					pos = null;
				} else if (++attempts < 2) {
					phase = Phase.EQUIP; // sunucu reddetti, bir daha dene
					wait = delay;
				} else {
					message(player, "Sunucu suyu kabul etmedi, gecikmeyi artırmayı dene", ChatFormatting.RED);
					pos = null;
				}
			}
		}
	}

	/** Kovayı ele al. @return false ise iptal */
	private static boolean equip(LocalPlayer player, MultiPlayerGameMode gm) {
		if (player.containerMenu != player.inventoryMenu) return false; // bir menü açık
		if (!player.inventoryMenu.getCarried().isEmpty()) return false;

		Inventory inv = player.getInventory();
		selected = inv.getSelectedSlot();
		bucketSlot = -1;
		if (inv.getItem(selected).is(Items.WATER_BUCKET)) bucketSlot = selected;
		for (int i = 0; i < 9 && bucketSlot < 0; i++) {
			if (inv.getItem(i).is(Items.WATER_BUCKET)) bucketSlot = i;
		}
		if (WLConfig.get().useInventory) {
			for (int i = 9; i < 36 && bucketSlot < 0; i++) {
				if (inv.getItem(i).is(Items.WATER_BUCKET)) bucketSlot = i;
			}
		}
		if (bucketSlot < 0) {
			message(player, "Su kovası yok!", ChatFormatting.RED);
			return false;
		}

		swapped = false;
		if (bucketSlot < 9) {
			inv.setSelectedSlot(bucketSlot); // useItem seçili slotu sunucuya kendisi bildirir
		} else {
			// Envanterdeki kovayı eldeki hotbar slotuyla yer değiştir
			gm.handleInventoryMouseClick(player.inventoryMenu.containerId, bucketSlot, selected, ClickType.SWAP, player);
			swapped = true;
		}
		return true;
	}

	private static void use(Minecraft mc, LocalPlayer player, MultiPlayerGameMode gm) {
		float oldY = player.getYRot();
		float oldX = player.getXRot();
		float[] rot = lookAt(player, Vec3.atCenterOf(pos));

		// Bakışı önce ayrı paketle sunucuya bildir, sonra kovayı kullan
		mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(rot[0], rot[1], player.onGround(), player.horizontalCollision));
		player.setYRot(rot[0]);
		player.setXRot(rot[1]);
		gm.useItem(player, InteractionHand.MAIN_HAND);
		player.setYRot(oldY);
		player.setXRot(oldX);
	}

	private static void restore(Minecraft mc, LocalPlayer player, MultiPlayerGameMode gm) {
		// Sunucudaki bakış yönünü oyuncunun gerçek bakışına geri döndür
		mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(
			player.getYRot(), player.getXRot(), player.onGround(), player.horizontalCollision));
		if (swapped) {
			gm.handleInventoryMouseClick(player.inventoryMenu.containerId, bucketSlot, selected, ClickType.SWAP, player);
			swapped = false;
		} else if (bucketSlot != selected) {
			player.getInventory().setSelectedSlot(selected);
		}
	}

	private static float[] lookAt(LocalPlayer player, Vec3 target) {
		Vec3 eye = player.getEyePosition();
		double dx = target.x - eye.x;
		double dy = target.y - eye.y;
		double dz = target.z - eye.z;
		double horiz = Math.sqrt(dx * dx + dz * dz);
		float yRot = Mth.wrapDegrees((float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F);
		float xRot = Mth.clamp((float) (-(Mth.atan2(dy, horiz) * (180.0 / Math.PI))), -90.0F, 90.0F);
		return new float[] { yRot, xRot };
	}

	static void message(LocalPlayer player, String text, ChatFormatting color) {
		if (!WLConfig.get().showMessages) return;
		player.displayClientMessage(Component.literal(text).withStyle(color), true);
	}
}
