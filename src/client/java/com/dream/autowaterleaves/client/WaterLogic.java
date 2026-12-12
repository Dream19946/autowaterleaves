package com.dream.autowaterleaves.client;

import java.util.ArrayDeque;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Yeni konan yaprağı su kovasıyla suya batırır. Sunucuların anti-cheat'ine takılmamak için
 * normal bir oyuncunun yapacağı gibi birkaç tick'e yayılır (aradaki gecikme ayarlanabilir):
 *
 * 1. Yaprak yerleşir, gecikme kadar beklenir.
 * 2. Kova ele alınır: hotbar'daysa o slota geçilir. Envanterdeyse envanter ekranı açılır,
 *    kova eldeki hotbar slotuyla yer değiştirir, envanter kapanır (geri koyarken de aynısı).
 * 3. Kamera yaprağa çevrilir. Bakış yönü oyunun kendi hareket paketiyle sunucuya gider (ekstra paket yok).
 * 4. Bir sonraki tick, yaprak gerçekten nişandaysa vanilla sağ tık sırası uygulanır
 *    (useItemOn -> useItem -> el sallama).
 * 5. Kamera ve eldeki eşya geri alınır, sunucu kabul etti mi kontrol edilir.
 */
public final class WaterLogic {
	private WaterLogic() {}

	private enum Phase { WAIT_PLACE, EQUIP, SWAP_IN, CLOSE_IN, AIM, USE, RESTORE, SWAP_OUT, CLOSE_OUT, VERIFY }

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
	private static float oldYRot, oldXRot;
	private static int aimTries;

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
				if (!equip(mc, player)) { pos = null; return; }
				oldYRot = player.getYRot();
				oldXRot = player.getXRot();
				aimTries = 0;
				phase = swapped ? Phase.SWAP_IN : Phase.AIM;
				wait = Math.max(1, delay);
			}
			case SWAP_IN -> {
				if (!(mc.screen instanceof InventoryScreen)) { swapped = false; pos = null; return; } // oyuncu kapattı
				// Envanterdeki kovayı eldeki hotbar slotuyla yer değiştir (envanter açıkken)
				gm.handleInventoryMouseClick(player.inventoryMenu.containerId, bucketSlot, selected, ClickType.SWAP, player);
				phase = Phase.CLOSE_IN;
				wait = Math.max(1, delay);
			}
			case CLOSE_IN -> {
				closeInventory(mc);
				phase = Phase.AIM;
				wait = Math.max(1, delay);
			}
			case AIM -> {
				aim(player);
				phase = Phase.USE; // bakış bir sonraki tick normal hareket paketiyle gider
			}
			case USE -> {
				if (!player.getMainHandItem().is(Items.WATER_BUCKET) || !needsWater(mc.level.getBlockState(pos))) {
					phase = Phase.RESTORE;
					return;
				}
				HitResult hr = player.pick(player.blockInteractionRange(), 1.0F, false);
				if (hr instanceof BlockHitResult bhr && hr.getType() == HitResult.Type.BLOCK && bhr.getBlockPos().equals(pos)) {
					use(player, gm, bhr);
					player.setYRot(oldYRot); // kamerayı hemen geri çevir, eşya gecikmeyle döner
					player.setXRot(oldXRot);
					phase = Phase.RESTORE;
					wait = Math.max(1, delay);
				} else if (++aimTries < 3) {
					aim(player); // fare oynadı ya da önü kapalı, tekrar nişan al
				} else {
					phase = Phase.RESTORE;
				}
			}
			case RESTORE -> {
				player.setYRot(oldYRot);
				player.setXRot(oldXRot);
				if (swapped) {
					if (mc.screen == null) mc.setScreen(new InventoryScreen(player));
					phase = Phase.SWAP_OUT;
					wait = Math.max(1, delay);
				} else {
					if (bucketSlot != selected) player.getInventory().setSelectedSlot(selected);
					phase = Phase.VERIFY;
					wait = 6; // sunucunun cevabı gelsin
				}
			}
			case SWAP_OUT -> {
				if (!(mc.screen instanceof InventoryScreen)) {
					if (mc.screen == null) mc.setScreen(new InventoryScreen(player)); // tekrar aç, sonraki tick dene
					wait = Math.max(1, delay);
					return;
				}
				gm.handleInventoryMouseClick(player.inventoryMenu.containerId, bucketSlot, selected, ClickType.SWAP, player);
				swapped = false;
				phase = Phase.CLOSE_OUT;
				wait = Math.max(1, delay);
			}
			case CLOSE_OUT -> {
				closeInventory(mc);
				phase = Phase.VERIFY;
				wait = 6;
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

	/** Kovayı bul ve ele almaya başla. @return false ise iptal */
	private static boolean equip(Minecraft mc, LocalPlayer player) {
		if (player.containerMenu != player.inventoryMenu) return false; // başka bir menü açık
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
			if (mc.screen != null) return false; // sohbet vs. açıkken envanteri açma
			mc.setScreen(new InventoryScreen(player)); // swap envanter açıkken yapılacak
			swapped = true;
		}
		return true;
	}

	private static void closeInventory(Minecraft mc) {
		if (mc.screen instanceof InventoryScreen screen) screen.onClose();
	}

	private static void aim(LocalPlayer player) {
		float[] rot = lookAt(player, Vec3.atCenterOf(pos));
		player.setYRot(rot[0]);
		player.setXRot(rot[1]);
	}

	/** Vanilla sağ tık sırası: önce bloğa kullan, olmazsa eşyayı kullan, sonra el salla. */
	private static void use(LocalPlayer player, MultiPlayerGameMode gm, BlockHitResult hit) {
		InteractionResult r = gm.useItemOn(player, InteractionHand.MAIN_HAND, hit);
		if (!r.consumesAction() && !(r instanceof InteractionResult.Fail)) {
			r = gm.useItem(player, InteractionHand.MAIN_HAND);
		}
		if (r instanceof InteractionResult.Success ok && ok.swingSource() == InteractionResult.SwingSource.CLIENT) {
			player.swing(InteractionHand.MAIN_HAND);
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
