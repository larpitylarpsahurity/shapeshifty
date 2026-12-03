package dev.shapeshifter.client;

import dev.shapeshifter.MorphData;
import dev.shapeshifter.Morphs;
import dev.shapeshifter.Payloads;
import dev.shapeshifter.Shapeshifter;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class ShapeshifterClient implements ClientModInitializer {
	private static final KeyBinding.Category CATEGORY =
			KeyBinding.Category.create(Identifier.of(Shapeshifter.MOD_ID, "main"));

	private static KeyBinding menuKey;
	private static KeyBinding abilityKey;

	@Override
	public void onInitializeClient() {
		menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.shapeshifter.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_M, CATEGORY));
		abilityKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.shapeshifter.ability", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			MorphClient.tick(client);
			if (client.player == null) {
				return;
			}
			while (menuKey.wasPressed()) {
				client.setScreen(new MorphScreen());
			}
			while (abilityKey.wasPressed()) {
				MorphData data = Morphs.get(client.player);
				if (data != null) {
					ClientPlayNetworking.send(new Payloads.UseAbility());
				}
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> MorphClient.reset());
	}
}
