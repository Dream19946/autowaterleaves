package com.dream.autowaterleaves.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Sadece geliştirme testi: -Dautowaterleaves.selftest=true ile çalışır.
 * Tek oyunculu dünyada yaprağı gerçek tıklamayla koyar, modun suyu koyup koymadığını kontrol eder.
 */
public final class SelfTest {
	private static int tick = -1;
	private static int fails = 0;
	private static float startYRot, startXRot;

	private SelfTest() {}

	public static void register() {
		if (!Boolean.getBoolean("autowaterleaves.selftest")) return;
		ClientTickEvents.END_CLIENT_TICK.register(SelfTest::onTick);
	}

	private static void onTick(Minecraft mc) {
		if (mc.player == null || mc.getSingleplayerServer() == null) return;
		tick++;
		MinecraftServer server = mc.getSingleplayerServer();
		WLConfig cfg = WLConfig.get(); // dosyaya kaydedilmez
		cfg.enabled = true;
		cfg.useInventory = true;

		// 1) Kova ana envanterde (slot 20), elde yaprak (slot 0)
		if (tick == 100) server.execute(() -> setup(server, 0, 20));
		if (tick == 115) place(mc, 0);
		if (tick == 190) server.execute(() -> check(server, "inv", 0, 0, 20));

		// 2) Kova hotbar'da (slot 6), elde yaprak (slot 2)
		if (tick == 200) server.execute(() -> setup(server, 2, 6));
		if (tick == 215) place(mc, 1);
		if (tick == 280) server.execute(() -> check(server, "hotbar", 1, 2, 6));

		// 3) Kova yok: yaprak kuru kalmalı
		if (tick == 300) server.execute(() -> setup(server, 0, -1));
		if (tick == 340) place(mc, 2);
		if (tick == 380) server.execute(() -> {
			ServerPlayer p = player(server);
			bool("nobucket dry", !p.level().getBlockState(leafPos(p, 2)).getOptionalValue(BlockStateProperties.WATERLOGGED).orElse(false));
			bool("nobucket leaves kept", count(p, Items.OAK_LEAVES) == 15);
		});

		// 4) Mod kapalı: kova olsa bile dokunmamalı
		if (tick == 400) server.execute(() -> setup(server, 0, 5));
		if (tick == 440) { cfg.enabled = false; place(mc, 3); }
		if (tick == 480) server.execute(() -> {
			ServerPlayer p = player(server);
			bool("disabled dry", !p.level().getBlockState(leafPos(p, 3)).getOptionalValue(BlockStateProperties.WATERLOGGED).orElse(false));
			bool("disabled bucket full", p.getInventory().getItem(5).is(Items.WATER_BUCKET));
			AutoWaterLeavesClient.LOGGER.info("SELFTEST DONE fails={}", fails);
		});
		if (tick > 440 && tick < 480) cfg.enabled = false;
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().get(0);
	}

	/** Oyuncunun önünde, ayak hizasında n. test bloğu (taş) ve üstüne gelecek yaprak. */
	private static BlockPos stonePos(ServerPlayer p, int n) {
		return p.blockPosition().offset(2, 0, n - 1);
	}

	private static BlockPos leafPos(ServerPlayer p, int n) {
		return stonePos(p, n).above();
	}

	private static void setup(MinecraftServer server, int leafSlot, int bucketSlot) {
		ServerPlayer p = player(server);
		p.setGameMode(GameType.SURVIVAL);
		ServerLevel level = (ServerLevel) p.level();
		// Alanı tamamen temizle: 4 taş, üstleri boş
		BlockPos base = p.blockPosition();
		for (int dx = 1; dx <= 3; dx++) for (int dy = 0; dy <= 3; dy++) for (int dz = -2; dz <= 3; dz++) {
			level.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
		}
		for (int n = 0; n < 4; n++) level.setBlock(stonePos(p, n), Blocks.STONE.defaultBlockState(), 3);
		p.getInventory().clearContent();
		p.getInventory().setItem(leafSlot, new ItemStack(Items.OAK_LEAVES, 16));
		p.getInventory().setItem(leafSlot == 0 ? 1 : 0, new ItemStack(Items.DIAMOND_SWORD));
		if (bucketSlot >= 0) p.getInventory().setItem(bucketSlot, new ItemStack(Items.WATER_BUCKET));
		p.getInventory().setSelectedSlot(leafSlot);
		p.containerMenu.broadcastChanges();
	}

	/** İstemciden gerçek sağ tık: taşın üst yüzüne yaprak koy. */
	private static void place(Minecraft mc, int n) {
		var player = mc.player;
		startYRot = player.getYRot();
		startXRot = player.getXRot();
		BlockPos stone = player.blockPosition().offset(2, 0, n - 1);
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(stone).add(0, 0.5, 0), Direction.UP, stone, false);
		mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
	}

	private static void check(MinecraftServer server, String name, int n, int leafSlot, int bucketSlot) {
		ServerPlayer p = player(server);
		var state = p.level().getBlockState(leafPos(p, n));
		bool(name + " leaf placed", state.is(Blocks.OAK_LEAVES));
		bool(name + " waterlogged", state.is(Blocks.OAK_LEAVES) && state.getValue(BlockStateProperties.WATERLOGGED));
		bool(name + " selected back", p.getInventory().getSelectedSlot() == leafSlot);
		expect(name + " leaves in hand", p.getInventory().getItem(leafSlot), Items.OAK_LEAVES, 15);
		expect(name + " empty bucket back", p.getInventory().getItem(bucketSlot), Items.BUCKET, 1);
		bool(name + " no water bucket left", count(p, Items.WATER_BUCKET) == 0);
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			boolean rot = Math.abs(mc.player.getYRot() - startYRot) < 0.01 && Math.abs(mc.player.getXRot() - startXRot) < 0.01;
			bool(name + " camera restored", rot);
			bool(name + " client selected back", mc.player.getInventory().getSelectedSlot() == leafSlot);
			bool(name + " inventory closed", mc.screen == null);
		});
	}

	private static int count(ServerPlayer p, Item item) {
		int c = 0;
		for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).is(item)) c += p.getInventory().getItem(i).getCount();
		return c;
	}

	private static void expect(String name, ItemStack s, Item item, int n) {
		boolean ok = s.is(item) && s.getCount() == n;
		log(name, ok, s.getCount() + "x" + s.getItem());
	}

	private static void bool(String name, boolean ok) {
		log(name, ok, "");
	}

	private static void log(String name, boolean ok, String detail) {
		if (!ok) fails++;
		AutoWaterLeavesClient.LOGGER.info("SELFTEST {} {} {}", ok ? "PASS" : "FAIL", name, detail);
	}
}
