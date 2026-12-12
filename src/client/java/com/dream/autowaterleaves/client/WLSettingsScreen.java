package com.dream.autowaterleaves.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Ayar ekranı: Mod Menu'den ya da ayar tuşundan açılır. */
public class WLSettingsScreen extends Screen {
	private final Screen parent;

	public WLSettingsScreen(Screen parent) {
		super(Component.literal("Auto Water Leaves"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		WLConfig cfg = WLConfig.get();
		int x = this.width / 2 - 100;
		int y = this.height / 2 - 50;

		addRenderableWidget(Button.builder(label("Mod", cfg.enabled), b -> {
			cfg.enabled = !cfg.enabled;
			b.setMessage(label("Mod", cfg.enabled));
		}).bounds(x, y, 200, 20).build());

		addRenderableWidget(Button.builder(label("Envanterden de al", cfg.useInventory), b -> {
			cfg.useInventory = !cfg.useInventory;
			b.setMessage(label("Envanterden de al", cfg.useInventory));
		}).bounds(x, y + 24, 200, 20).build());

		addRenderableWidget(Button.builder(label("Bilgi mesajları", cfg.showMessages), b -> {
			cfg.showMessages = !cfg.showMessages;
			b.setMessage(label("Bilgi mesajları", cfg.showMessages));
		}).bounds(x, y + 48, 200, 20).build());

		addRenderableWidget(Button.builder(delayLabel(cfg.delayTicks), b -> {
			cfg.delayTicks = (cfg.delayTicks + 1) % 11; // 0..10, sağ tık yok: sona gelince başa döner
			b.setMessage(delayLabel(cfg.delayTicks));
		}).bounds(x, y + 72, 200, 20).build());

		addRenderableWidget(Button.builder(Component.literal("Bitti"), b -> onClose())
			.bounds(x, y + 108, 200, 20).build());
	}

	private static Component delayLabel(int ticks) {
		return Component.literal("Gecikme: " + ticks + " tick (" + (ticks * 50) + " ms)");
	}

	private static Component label(String name, boolean on) {
		return Component.literal(name + ": " + (on ? "§aAçık" : "§cKapalı"));
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta);
		g.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 80, 0xFFFFFFFF);
		g.drawCenteredString(this.font,
			Component.literal("Yaprak koyunca su kovasıyla otomatik suya batırır"),
			this.width / 2, this.height / 2 - 66, 0xFFAAAAAA);
	}

	@Override
	public void onClose() {
		WLConfig.get().save();
		this.minecraft.setScreen(parent);
	}
}
