package net.shuuphe.capecanvas.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.network.chat.Component;
import net.shuuphe.capecanvas.client.cape.CapeManager;
import net.shuuphe.capecanvas.client.cape.CapeStorage;
import net.shuuphe.capecanvas.client.screen.CapeSelectScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CapeCanvasClient implements ClientModInitializer {
    public static final String MOD_ID = "capecanvas";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final int FIRST_ROW_Y = 40;
    private static final int ROW_PITCH = 25;
    private static final int VANILLA_ROWS = 4;
    private static final int BUTTON_WIDTH = 150;
    private static final String BUTTON_TEXT = "Select Cape";

    @Override
    public void onInitializeClient() {
        CapeStorage.init();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> CapeManager.reload());
        ClientTickEvents.END_CLIENT_TICK.register(client -> CapeManager.tick());
        ScreenEvents.AFTER_INIT.register(CapeCanvasClient::onScreenInit);
    }

    private static void onScreenInit(Minecraft client, Screen screen, int width, int height) {
        if (!(screen instanceof SkinCustomizationScreen)) {
            return;
        }
        Screens.getWidgets(screen).removeIf(w -> w instanceof Button b
                && b.getMessage().getString().equals(BUTTON_TEXT));

        Button selectCapeButton = Button.builder(
                        Component.literal(BUTTON_TEXT),
                        button -> client.gui.setScreen(new CapeSelectScreen(screen)))
                .pos(width / 2 - BUTTON_WIDTH / 2, FIRST_ROW_Y + VANILLA_ROWS * ROW_PITCH + 2)
                .size(BUTTON_WIDTH, 20)
                .build();
        Screens.getWidgets(screen).add(selectCapeButton);
        ScreenMouseEvents.allowMouseClick(screen).register((clickedScreen, event) ->
                !(Screens.getWidgets(clickedScreen).contains(selectCapeButton)
                        && selectCapeButton.mouseClicked(event, false)));
    }
}