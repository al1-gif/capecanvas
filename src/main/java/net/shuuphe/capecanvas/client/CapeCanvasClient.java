package net.shuuphe.capecanvas.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.shuuphe.capecanvas.client.cape.CapeManager;
import net.shuuphe.capecanvas.client.cape.CapeStorage;
import net.shuuphe.capecanvas.client.screen.CapeSelectScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;


@Mod(value = CapeCanvasClient.MOD_ID, dist = Dist.CLIENT)
public class CapeCanvasClient {
    public static final String MOD_ID = "capecanvas";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final int FIRST_ROW_Y = 40;
    private static final int ROW_PITCH = 25;
    private static final int VANILLA_ROWS = 4;
    private static final int BUTTON_WIDTH = 150;
    private static final String BUTTON_TEXT = "Select Cape";

    private static Button selectCapeButton = null;
    private static Screen buttonScreen = null;
    private static boolean started = false;

    public CapeCanvasClient(IEventBus modEventBus) {
        CapeStorage.init();
        NeoForge.EVENT_BUS.addListener(CapeCanvasClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(CapeCanvasClient::onScreenInit);
        NeoForge.EVENT_BUS.addListener(CapeCanvasClient::onMouseClick);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        if (!started) {
            started = true;
            CapeManager.reload();
        }
        CapeManager.tick();
    }

    private static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!(screen instanceof SkinCustomizationScreen)) {
            selectCapeButton = null;
            buttonScreen = null;
            return;
        }
        Minecraft client = Minecraft.getInstance();

        for (GuiEventListener listener : List.copyOf(event.getListenersList())) {
            if (listener instanceof Button b && b.getMessage().getString().equals(BUTTON_TEXT)) {
                event.removeListener(b);
            }
        }

        Button button = Button.builder(
                        Component.literal(BUTTON_TEXT),
                        b -> client.gui.setScreen(new CapeSelectScreen(screen)))
                .pos(screen.width / 2 - BUTTON_WIDTH / 2, FIRST_ROW_Y + VANILLA_ROWS * ROW_PITCH + 2)
                .size(BUTTON_WIDTH, 20)
                .build();
        event.addListener(button);
        selectCapeButton = button;
        buttonScreen = screen;
    }

    private static void onMouseClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (selectCapeButton == null || event.getScreen() != buttonScreen) {
            return;
        }
        if (selectCapeButton.mouseClicked(event.getMouseButtonEvent(), false)) {
            event.setCanceled(true);
        }
    }
}