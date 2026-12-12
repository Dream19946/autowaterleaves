package com.dream.autowaterleaves.client;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

/** config/autowaterleaves.json */
public class WLConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("autowaterleaves.json");
	private static WLConfig instance;

	/** Mod açık mı. */
	public boolean enabled = true;
	/** Su kovası hotbar'da yoksa ana envanterde de ara. */
	public boolean useInventory = true;
	/** Ekranın altında bilgi mesajı göster. */
	public boolean showMessages = true;
	/** Adımlar arası bekleme (tick, 20 tick = 1 saniye). Sunucuda çalışmazsa artır. */
	public int delayTicks = 3;

	public static WLConfig get() {
		if (instance == null) load();
		return instance;
	}

	public static void load() {
		try {
			if (Files.exists(FILE)) {
				try (Reader r = Files.newBufferedReader(FILE)) {
					instance = GSON.fromJson(r, WLConfig.class);
				}
			}
		} catch (Exception e) {
			AutoWaterLeavesClient.LOGGER.warn("autowaterleaves.json okunamadı", e);
		}
		if (instance == null) instance = new WLConfig();
	}

	public void save() {
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer w = Files.newBufferedWriter(FILE)) {
				GSON.toJson(this, w);
			}
		} catch (Exception e) {
			AutoWaterLeavesClient.LOGGER.warn("autowaterleaves.json yazılamadı", e);
		}
	}
}
