package com.dream.autowaterleaves.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Yeni konan yaprağı su kovasıyla suya batırır:
 * kovayı ele al (hotbar'daysa o slota geç, envanterdeyse eldeki slotla yer değiştir),
 * yaprağa bakıp kovayı kullan, sonra eldeki eşyayı ve bakış yönünü eski haline getir.
 */
public final class WaterLogic {
	private WaterLogic() {}

	public static boolean needsWater(BlockState state) {
		return state.getBlock() instanceof LeavesBlock
			&& state.hasProperty(BlockStateProperties.WATERLOGGED)
			&& !state.getValue(BlockStateProperties.WATERLOGGED);
	}

	/** @return true ise su konuldu */
	public static boolean waterLeaf(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		MultiPlayerGameMode gm = mc.gameMode;
		if (player == null || gm == null || mc.level == null) return false;
		if (player.containerMenu != player.inventoryMenu) return false; // bir menü açıksa dokunma
		if (!player.inventoryMenu.getCarried().isEmpty()) return false;
		if (!needsWater(mc.level.getBlockState(pos))) return false;

		WLConfig cfg = WLConfig.get();
		Inventory inv = player.getInventory();
		int selected = inv.getSelectedSlot();

		// Kovayı bul: önce eldeki, sonra hotbar, sonra (ayar açıksa) ana envanter
		int slot = -1;
		if (inv.getItem(selected).is(Items.WATER_BUCKET)) slot = selected;
		for (int i = 0; i < 9 && slot < 0; i++) {
			if (inv.getItem(i).is(Items.WATER_BUCKET)) slot = i;
		}
		if (cfg.useInventory) {
			for (int i = 9; i < 36 && slot < 0; i++) {
				if (inv.getItem(i).is(Items.WATER_BUCKET)) slot = i;
			}
		}
		if (slot < 0) {
			message(player, "Su kovası yok!", ChatFormatting.RED);
			return false;
		}

		float oldY = player.getYRot();
		float oldX = player.getXRot();

		// 1) Kovayı ele al
		boolean swapped = false;
		if (slot < 9) {
			inv.setSelectedSlot(slot); // useItem eldeki slotu sunucuya kendisi bildirir
		} else {
			// Envanterdeki kovayı eldeki hotbar slotuyla yer değiştir (envanter menüsünde slot numarası aynı)
			gm.handleInventoryMouseClick(player.inventoryMenu.containerId, slot, selected, ClickType.SWAP, player);
			swapped = true;
		}

		// 2) Yaprağa bak ve kovayı kullan
		lookAt(player, Vec3.atCenterOf(pos));
		gm.useItem(player, InteractionHand.MAIN_HAND);

		// 3) Her şeyi geri al
		player.setYRot(oldY);
		player.setXRot(oldX);
		if (swapped) {
			gm.handleInventoryMouseClick(player.inventoryMenu.containerId, slot, selected, ClickType.SWAP, player);
		} else if (slot != selected) {
			inv.setSelectedSlot(selected);
		}

		boolean ok = !needsWater(mc.level.getBlockState(pos));
		if (ok) message(player, "Yaprak suya batırıldı", ChatFormatting.AQUA);
		return ok;
	}

	private static void lookAt(LocalPlayer player, Vec3 target) {
		Vec3 eye = player.getEyePosition();
		double dx = target.x - eye.x;
		double dy = target.y - eye.y;
		double dz = target.z - eye.z;
		double horiz = Math.sqrt(dx * dx + dz * dz);
		float yRot = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
		float xRot = (float) (-(Mth.atan2(dy, horiz) * (180.0 / Math.PI)));
		player.setYRot(Mth.wrapDegrees(yRot));
		player.setXRot(Mth.clamp(xRot, -90.0F, 90.0F));
	}

	static void message(LocalPlayer player, String text, ChatFormatting color) {
		if (!WLConfig.get().showMessages) return;
		player.displayClientMessage(Component.literal(text).withStyle(color), true);
	}

	static ItemStack held(LocalPlayer player) {
		return player.getMainHandItem();
	}
}
