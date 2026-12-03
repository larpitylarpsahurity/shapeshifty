package dev.shapeshifter.client;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import dev.shapeshifter.ModAttachments;
import dev.shapeshifter.MorphData;
import dev.shapeshifter.Morphs;
import dev.shapeshifter.Payloads;
import dev.shapeshifter.Variants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.EntityType;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Pick one of your unlocked forms, choose a style / baby, and transform. */
public class MorphScreen extends Screen {
	private static final int COLS = 5;
	private static final int ROWS = 6;
	private static final int CELL_W = 70;
	private static final int CELL_H = 20;
	private static final int GAP = 4;

	private List<Identifier> ids = List.of();
	private int page;
	private Identifier selected;
	private int style;
	private boolean baby;

	public MorphScreen() {
		super(Text.translatable("shapeshifter.screen.title"));
	}

	@Override
	protected void init() {
		var player = MinecraftClient.getInstance().player;
		if (player != null) {
			boolean all = player.isCreative();
			List<Identifier> source = all ? Morphs.morphableIds()
					: player.getAttachedOrElse(ModAttachments.UNLOCKED, List.of());
			ids = source.stream()
					.filter(id -> Registries.ENTITY_TYPE.containsId(id)
							&& Morphs.isMorphable(Registries.ENTITY_TYPE.get(id)))
					.sorted(Comparator.comparing(id -> Morphs.name(id).getString()))
					.toList();
		}

		int perPage = COLS * ROWS;
		int pages = Math.max(1, (ids.size() + perPage - 1) / perPage);
		page = Math.min(page, pages - 1);

		int gridW = COLS * CELL_W + (COLS - 1) * GAP;
		int startX = (width - gridW) / 2;
		int startY = 32;

		for (int i = 0; i < perPage; i++) {
			int index = page * perPage + i;
			if (index >= ids.size()) {
				break;
			}
			Identifier id = ids.get(index);
			int x = startX + (i % COLS) * (CELL_W + GAP);
			int y = startY + (i / COLS) * (CELL_H + GAP);
			Text label = Morphs.name(id);
			if (id.equals(selected)) {
				label = Text.literal("> ").append(label);
			}
			addDrawableChild(ButtonWidget.builder(label, b -> select(id))
					.dimensions(x, y, CELL_W, CELL_H).build());
		}

		int navY = startY + ROWS * (CELL_H + GAP) + 4;
		addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> changePage(-1))
				.dimensions(width / 2 - 70, navY, 30, CELL_H).build()).active = page > 0;
		addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> changePage(1))
				.dimensions(width / 2 + 40, navY, 30, CELL_H).build()).active = page < pages - 1;

		int actionY = navY + CELL_H + 8;
		int x = startX;
		EntityType<?> type = selected == null ? null : Registries.ENTITY_TYPE.get(selected);

		if (type != null && Variants.styleCount(type) > 1) {
			Text styleLabel = Text.translatable("shapeshifter.style", pretty(Variants.styleKey(type, style)));
			addDrawableChild(ButtonWidget.builder(styleLabel, b -> {
				style = (style + 1) % Variants.styleCount(type);
				clearAndInit();
			}).dimensions(x, actionY, 150, CELL_H).build());
			x += 154;
		}
		var world = MinecraftClient.getInstance().world;
		if (type != null && world != null && Variants.supportsBaby(type, world)) {
			Text babyLabel = Text.translatable(baby ? "shapeshifter.baby.on" : "shapeshifter.baby.off");
			addDrawableChild(ButtonWidget.builder(babyLabel, b -> {
				baby = !baby;
				clearAndInit();
			}).dimensions(x, actionY, 80, CELL_H).build());
		}

		int endY = actionY + CELL_H + GAP;
		addDrawableChild(ButtonWidget.builder(Text.translatable("shapeshifter.transform"), b -> {
			if (selected != null) {
				ClientPlayNetworking.send(new Payloads.MorphRequest(selected,
						style | (baby ? MorphData.BABY_FLAG : 0)));
				close();
			}
		}).dimensions(width / 2 - 154, endY, 150, CELL_H).build()).active = selected != null;
		addDrawableChild(ButtonWidget.builder(Text.translatable("shapeshifter.human"), b -> {
			ClientPlayNetworking.send(new Payloads.Unmorph());
			close();
		}).dimensions(width / 2 + 4, endY, 150, CELL_H).build());
	}

	private void select(Identifier id) {
		selected = id;
		style = 0;
		baby = false;
		clearAndInit();
	}

	private void changePage(int delta) {
		page += delta;
		clearAndInit();
	}

	private static Text pretty(String key) {
		String text = key.replace('_', ' ');
		return Text.literal(text.isEmpty() ? text : text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1));
	}

	@Override
	public void render(DrawContext context, int mouseX, int mouseY, float delta) {
		super.render(context, mouseX, mouseY, delta);
		context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 12, 0xFFFFFFFF);
		if (ids.isEmpty()) {
			context.drawCenteredTextWithShadow(textRenderer,
					Text.translatable("shapeshifter.screen.empty"), width / 2, height / 2, 0xFFAAAAAA);
		}
	}
}
