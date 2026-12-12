package com.dream.autowaterleaves.client;

import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.LeavesBlock;

public class AutoWaterLeavesClient implements ClientModInitializer {
	public static final String MOD_ID = "autowaterleaves";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final KeyMapping.Category CATEGORY =
		KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

	private static KeyMapping toggleKey;
	private static KeyMapping settingsKey;

	/** Konulmasını beklediğimiz yaprağın yeri ve kaç tick'tir beklediğimiz. */
	private static BlockPos pendingPos;
	private static int pendingTicks;

	@Override
	public void onInitializeClient() {
		WLConfig.load();

		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.autowaterleaves.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY));
		settingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
			"key.autowaterleaves.settings", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));

		// Yaprak koyma tıklamasını yakala (sadece istemci tarafında, sunucuda mod gerekmez)
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!level.isClientSide() || !WLConfig.get().enabled) return InteractionResult.PASS;
			ItemStack stack = player.getItemInHand(hand);
			if (stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof LeavesBlock) {
				pendingPos = new BlockPlaceContext(player, hand, stack, hit).getClickedPos();
				pendingTicks = 0;
			}
			return InteractionResult.PASS;
		});

		ClientTickEvents.END_CLIENT_TICK.register(AutoWaterLeavesClient::onTick);
		SelfTest.register();
	}

	private static void onTick(Minecraft mc) {
		while (toggleKey.consumeClick()) {
			WLConfig cfg = WLConfig.get();
			cfg.enabled = !cfg.enabled;
			cfg.save();
			if (mc.player != null) {
				mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
					"Auto Water Leaves: " + (cfg.enabled ? "Açık" : "Kapalı"))
					.withStyle(cfg.enabled ? ChatFormatting.GREEN : ChatFormatting.RED), true);
			}
		}
		while (settingsKey.consumeClick()) {
			if (mc.screen == null) mc.setScreen(new WLSettingsScreen(null));
		}

		if (pendingPos == null) return;
		if (mc.level == null || mc.player == null || !WLConfig.get().enabled) {
			pendingPos = null;
			return;
		}
		// Yaprak yerleşince (istemci tahmini ya da sunucu cevabı) suyla doldur
		if (WaterLogic.needsWater(mc.level.getBlockState(pendingPos))) {
			BlockPos pos = pendingPos;
			pendingPos = null;
			WaterLogic.waterLeaf(pos);
		} else if (++pendingTicks > 10) {
			pendingPos = null; // yaprak hiç konmadı
		}
	}
}
