package net.shuuphe.capecanvas.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerSkin;
import net.shuuphe.capecanvas.client.CapeCanvasClient;
import net.shuuphe.capecanvas.client.cape.CapeManager;
import net.shuuphe.capecanvas.client.cape.CapeStorage;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

public class CapeSelectScreen extends Screen {

    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREEN = 0xFF55FF55;
    private static final int SHADE = 0x60000000;
    private static final int LINE_DARK = 0xBF000000;
    private static final int LINE_LIGHT = 0x33FFFFFF;
    private static final int BAR = 33;
    private static final int THUMB_W = 30;
    private static final int THUMB_H = 48;
    private static final int THUMB_GAP = 3;
    private static final int GRID_PAD = 5;
    private static final int SCROLLBAR_W = 6;
    private static final String MENU_TEXT = "Delete Cape";
    private static final int MENU_H = 18;
    private static final int MENU_BG = 0xFF303030;
    private static final int MENU_BG_HOVER = 0xFF5A5A5A;
    private final Screen parent;
    private int index = -1; // -1 means none
    private Path current;
    private int rowOffset = 0;
    private int cols = 1;
    private int rows = 1;
    private long stamp;
    private int tickCount;
    private Button equipButton;
    private Path menuFile;
    private int menuX, menuY;
    private boolean draggingScrollbar = false;
    private boolean draggingModel = false;
    private float spin = 0.0F;
    private Supplier<PlayerSkin> skinLookup;
    private int footerY, splitY, dividerX, equipY;
    private static SDL_DialogFileCallback dialogCallback;
    private static SDL_DialogFileFilter.Buffer dialogFilters;
    private static boolean dialogOpen = false;
    private static CapeSelectScreen pickerOwner;

    public CapeSelectScreen(Screen parent) {
        super(Component.literal("Cape Selection Screen"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        CapeManager.setThumbsAnimating(true);
        reloadCapes(current != null ? current : CapeStorage.getSelectedFile());

        if (skinLookup == null) {
            skinLookup = this.minecraft.getSkinManager().createLookup(this.minecraft.getGameProfile(), false);
        }

        int w = this.width;
        int cx = w / 2;
        footerY = this.height - BAR;
        int contentH = footerY - BAR;
        splitY = BAR + contentH * 70 / 100;
        dividerX = w * 512 / 1000;
        equipY = BAR + (splitY - BAR) * 78 / 100;

        this.addRenderableWidget(Button.builder(Component.literal("Upload Cape"), b -> openFilePicker())
                .pos(6, 6).size(104, 20).build());
        equipButton = this.addRenderableWidget(Button.builder(Component.literal("Equip"), b -> toggleEquip())
                .pos(cx - 52, equipY).size(104, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .pos(cx - 100, footerY + 7).size(200, 20).build());

        int usableW = w - SCROLLBAR_W - 4 - (dividerX + GRID_PAD);
        int usableH = footerY - (splitY + GRID_PAD);
        cols = Math.max(1, (usableW + THUMB_GAP) / (THUMB_W + THUMB_GAP));
        rows = Math.max(1, (usableH + THUMB_GAP) / (THUMB_H + THUMB_GAP));
        rowOffset = Math.min(rowOffset, maxRowOffset());

        setIndex(index);
    }

    private void reloadCapes(Path keep) {
        menuFile = null;
        CapeManager.reloadPreviews();
        stamp = CapeStorage.stamp();
        index = keep == null ? -1 : CapeManager.indexOf(keep);
    }

    private int modelHalfWidth() {
        int modelHeight = equipY - 6 - (BAR + 20);
        return Math.max(70, Math.round(modelHeight * 0.44F * 0.8F));
    }

    private void showPreview(Path file) {
        int modelHeight = equipY - 6 - (BAR + 20);

        double capeWidthOnScreen = modelHeight * 0.44 * 0.586 * this.minecraft.getWindow().getGuiScale();
        CapeManager.setModelPreview(file, Math.max(1, (int) Math.ceil(capeWidthOnScreen / 10.0)));
    }

    private void setIndex(int newIndex) {
        index = newIndex >= 0 && newIndex < CapeManager.count() ? newIndex : -1;
        current = CapeManager.getFile(index);

        showPreview(current);

        if (index >= 0) {
            int row = index / cols;
            if (row < rowOffset) {
                rowOffset = row;
            } else if (row >= rowOffset + rows) {
                rowOffset = row - rows + 1;
            }
        }
        updateButtons();
    }

    private int maxRowOffset() {
        int totalRows = (CapeManager.count() + cols - 1) / cols;
        return Math.max(0, totalRows - rows);
    }

    private void scroll(int direction) {
        menuFile = null;
        rowOffset = Math.max(0, Math.min(rowOffset + direction, maxRowOffset()));
    }

    private boolean isEquipped(int capeIndex) {
        Path file = CapeManager.getFile(capeIndex);
        return file != null && file.equals(CapeStorage.getSelectedFile());
    }

    private void deleteCape(Path file) {
        boolean wasEquipped = file.equals(CapeStorage.getSelectedFile());
        if (!CapeStorage.delete(file)) {
            return;
        }
        if (wasEquipped) {
            CapeStorage.setSelectedName("");
            CapeManager.reload();
        }
        reloadCapes(file.equals(current) ? null : current);
        rowOffset = Math.min(rowOffset, maxRowOffset());
        setIndex(index);
    }

    private int menuWidth() {
        return this.font.width(MENU_TEXT) + 16;
    }

    private boolean inMenu(double x, double y) {
        return x >= menuX && x < menuX + menuWidth() && y >= menuY && y < menuY + MENU_H;
    }

    private void drawMenu(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (menuFile == null) {
            return;
        }
        int w = menuWidth();
        graphics.fill(menuX - 1, menuY - 1, menuX + w + 1, menuY + MENU_H + 1, 0xFF000000);
        graphics.fill(menuX, menuY, menuX + w, menuY + MENU_H, inMenu(mouseX, mouseY) ? MENU_BG_HOVER : MENU_BG);
        graphics.centeredText(this.font, MENU_TEXT, menuX + w / 2, menuY + (MENU_H - 8) / 2, WHITE);
    }

    private void toggleEquip() {
        Path file = CapeManager.getFile(index);
        if (file == null) {
            return;
        }
        boolean unequipping = isEquipped(index);
        CapeStorage.setSelectedName(unequipping ? "" : file.getFileName().toString());
        CapeManager.reload();
        //fixed tini tiny issue of the green highlighting even when unequipped
        if (unequipping) {
            setIndex(-1);
        } else {
            showPreview(file);
            updateButtons();
        }
    }

    private void updateButtons() {
        equipButton.active = index >= 0;
        equipButton.setMessage(Component.literal(isEquipped(index) ? "Unequip" : "Equip"));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // an open menu gets the click first, any click closes it
        if (menuFile != null) {
            Path target = menuFile;
            menuFile = null;
            if (inMenu(event.x(), event.y())) {
                if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                    this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
                    deleteCape(target);
                }
                return true;
            }
        }
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
            int cape = capeAt(event.x(), event.y());
            if (cape < 0) {
                return false;
            }
            menuFile = CapeManager.getFile(cape);
            menuX = Math.min((int) event.x(), this.width - menuWidth() - 2);
            menuY = Math.min((int) event.y(), this.height - MENU_H - 2);
            return true;
        }
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (event.x() >= this.width - SCROLLBAR_W - 4 && event.y() >= splitY && event.y() < footerY) {
            draggingScrollbar = true;
            scrollTo(event.y());
            return true;
        }
        if (Math.abs(event.x() - this.width / 2.0) < modelHalfWidth() && event.y() > BAR && event.y() < equipY) {
            draggingModel = true;
            return true;
        }
        int cape = capeAt(event.x(), event.y());
        if (cape >= 0) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
            setIndex(cape);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingScrollbar) {
            scrollTo(event.y());
            return true;
        }
        if (draggingModel) {
            spin = (spin - (float) dx * 1.85F) % 360.0F;
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingScrollbar = false;
        draggingModel = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= dividerX && mouseY >= splitY && mouseY < footerY && scrollY != 0) {
            scroll(scrollY > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void scrollTo(double mouseY) {
        double t = (mouseY - (splitY + 3)) / Math.max(1, footerY - splitY - 6);
        rowOffset = (int) Math.round(Math.max(0.0, Math.min(1.0, t)) * maxRowOffset());
    }

    private int capeAt(double mouseX, double mouseY) {
        double x = mouseX - (dividerX + GRID_PAD);
        double y = mouseY - (splitY + GRID_PAD);
        if (x < 0 || y < 0) {
            return -1;
        }
        int c = (int) (x / (THUMB_W + THUMB_GAP));
        int r = (int) (y / (THUMB_H + THUMB_GAP));
        if (c >= cols || r >= rows
                || x % (THUMB_W + THUMB_GAP) >= THUMB_W || y % (THUMB_H + THUMB_GAP) >= THUMB_H) {
            return -1;
        }
        int i = (rowOffset + r) * cols + c;
        return i < CapeManager.count() ? i : -1;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        for (Path file : files) {
            try {
                CapeStorage.importCape(file);
            } catch (IOException | RuntimeException e) {
                CapeCanvasClient.LOGGER.warn("Couldn't import {}", file, e);
            }
        }
        reloadCapes(current);
        setIndex(index);
    }

    private void openFilePicker() {
        if (dialogOpen) {
            return;
        }
        if (dialogCallback == null) {
            dialogCallback = SDL_DialogFileCallback.create((userdata, fileList, filter) -> {
                long first = fileList == 0L ? 0L : MemoryUtil.memGetAddress(fileList);
                String picked = first == 0L ? null : MemoryUtil.memUTF8(first);
                if (fileList == 0L) {
                    CapeCanvasClient.LOGGER.warn("Couldn't open the file picker");
                }
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> {
                    dialogOpen = false;
                    CapeSelectScreen owner = pickerOwner;
                    pickerOwner = null;
                    if (picked == null) {
                        return;
                    }
                    Path file = Path.of(picked);
                    if (owner != null) {
                        owner.onFilesDrop(List.of(file));
                        return;
                    }
                    // the screen was closed while the picker was open, so just save the file into the folder
                    try {
                        CapeStorage.importCape(file);
                    } catch (IOException | RuntimeException e) {
                        CapeCanvasClient.LOGGER.warn("Couldn't import {}", file, e);
                    }
                });
            });
            dialogFilters = SDL_DialogFileFilter.calloc(1);
            dialogFilters.get(0)
                    .name(MemoryUtil.memUTF8("Images"))
                    .pattern(MemoryUtil.memUTF8("png;jpg;jpeg;gif;bmp"));
        }
        dialogOpen = true;
        pickerOwner = this;
        String startFolder = CapeStorage.capeDir().toAbsolutePath() + File.separator;
        SDLDialog.SDL_ShowOpenFileDialog(dialogCallback, 0L, this.minecraft.getWindow().handle(),
                dialogFilters, (CharSequence) startFolder, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (++tickCount % 20 == 0 && CapeStorage.stamp() != stamp) {
            reloadCapes(current);
            setIndex(index);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        int w = this.width;
        int cx = w / 2;

        graphics.fill(0, BAR, w, footerY, SHADE);
        graphics.fill(0, BAR - 2, w, BAR - 1, LINE_LIGHT);
        graphics.fill(0, BAR - 1, w, BAR, LINE_DARK);
        graphics.fill(0, footerY, w, footerY + 1, LINE_DARK);
        graphics.fill(0, footerY + 1, w, footerY + 2, LINE_LIGHT);

        graphics.fill(0, splitY - 1, w, splitY, LINE_DARK);
        graphics.fill(dividerX, splitY, dividerX + 1, footerY, LINE_DARK);

        graphics.centeredText(this.font, this.title, cx, 8, WHITE);

        int dropCx = dividerX / 2;
        int dropCy = (splitY + footerY) / 2;
        graphics.centeredText(this.font, "drag and drop", dropCx, dropCy - 12, WHITE);
        graphics.centeredText(this.font, "png, jpg, jpeg, gif and bmp file here", dropCx, dropCy + 3, WHITE);

        int halfW = modelHalfWidth();
        drawPlayer(graphics, cx - halfW, BAR + 20, cx + halfW, equipY - 6, mouseX, mouseY, graphics.partialTicks());

        super.extractRenderState(graphics);

        drawGrid(graphics);
        drawScrollbar(graphics);
        drawMenu(graphics, mouseX, mouseY);
    }

    private void drawGrid(GuiGraphicsExtractor graphics) {
        int first = rowOffset * cols;
        int last = Math.min(CapeManager.count(), first + rows * cols);
        for (int i = first; i < last; i++) {
            int cell = i - first;
            drawThumb(graphics,
                    dividerX + GRID_PAD + (cell % cols) * (THUMB_W + THUMB_GAP),
                    splitY + GRID_PAD + (cell / cols) * (THUMB_H + THUMB_GAP), i);
        }
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics) {
        int x = this.width - SCROLLBAR_W - 2;
        int top = splitY + 3;
        int bottom = footerY - 3;
        int max = maxRowOffset();
        int trackH = bottom - top;
        int handleH = max == 0 ? trackH : Math.max(8, trackH * rows / (rows + max));
        int handleY = max == 0 ? top : top + (trackH - handleH) * rowOffset / max;

        graphics.fill(x, top, x + SCROLLBAR_W, bottom, 0xFF000000);
        graphics.fill(x, handleY, x + SCROLLBAR_W, handleY + handleH, 0xFF808080);
        graphics.fill(x, handleY, x + SCROLLBAR_W - 1, handleY + handleH - 1, 0xFFC0C0C0);
    }

    private void drawThumb(GuiGraphicsExtractor graphics, int x, int y, int capeIndex) {
        int outline = isEquipped(capeIndex) ? GREEN : (capeIndex == index ? WHITE : 0);
        if (outline != 0) {
            graphics.fill(x - 1, y - 1, x + THUMB_W + 1, y, outline);
            graphics.fill(x - 1, y + THUMB_H, x + THUMB_W + 1, y + THUMB_H + 1, outline);
            graphics.fill(x - 1, y, x, y + THUMB_H, outline);
            graphics.fill(x + THUMB_W, y, x + THUMB_W + 1, y + THUMB_H, outline);
        }

        Identifier preview = CapeManager.getPreview(capeIndex);
        if (preview == null) {
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(0.5F, 0.5F);
        graphics.blit(GuiPipeline.TEXTURED, preview, 0, 0, 0.0F, 0.0F, 60, 96, 60, 96);
        graphics.pose().popMatrix();
    }

    private void drawPlayer(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1,
                            int mouseX, int mouseY, float delta) {
        AvatarRenderState state = new AvatarRenderState();
        state.entityType = EntityTypes.PLAYER;
        state.ageInTicks = tickCount + delta;
        state.lightCoords = 15728880;
        state.boundingBoxWidth = 0.6F;
        state.boundingBoxHeight = 1.8F;
        state.pose = Pose.STANDING;

        state.showHat = isShown(PlayerModelPart.HAT);
        state.showJacket = isShown(PlayerModelPart.JACKET);
        state.showLeftSleeve = isShown(PlayerModelPart.LEFT_SLEEVE);
        state.showRightSleeve = isShown(PlayerModelPart.RIGHT_SLEEVE);
        state.showLeftPants = isShown(PlayerModelPart.LEFT_PANTS_LEG);
        state.showRightPants = isShown(PlayerModelPart.RIGHT_PANTS_LEG);
        state.showCape = true;

        Identifier preview = CapeManager.getModelPreview();
        PlayerSkin skin = skinLookup.get();
        ClientAsset.Texture cape = preview == null
                ? null
                : new ClientAsset.ResourceTexture(preview, preview);
        state.skin = new PlayerSkin(skin.body(), cape, skin.elytra(), skin.model(), skin.secure());

        float centerX = (x0 + x1) / 2.0F;
        float headY = y0 + (y1 - y0) * 0.2F;
        float yaw = (float) Math.max(-1.1, Math.min(1.1, Math.atan((centerX - mouseX) / 140.0))) * 40.0F;
        float pitch = (float) Math.max(-1.1, Math.min(1.1, Math.atan((headY - mouseY) / 40.0))) * 20.0F;
        state.bodyRot = spin + yaw;
        state.yRot = 0.0F;
        state.xRot = 0.0F;

        float size = (y1 - y0) * 0.44F;
        Vector3f translation = new Vector3f(0.0F, state.boundingBoxHeight / 2.0F + 0.0625F, 0.0F);
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf xRotation = new Quaternionf().rotateX(pitch * ((float) Math.PI / 180.0F));
        rotation.mul(xRotation);
        graphics.entity(state, size, translation, rotation, xRotation, x0, y0, x1, y1);
    }

    private boolean isShown(PlayerModelPart part) {
        return this.minecraft.options.isModelPartEnabled(part);
    }

    @Override
    public void removed() {
        if (pickerOwner == this) {
            pickerOwner = null;
        }
        CapeManager.setThumbsAnimating(false);
        CapeManager.clearModelPreview();
        super.removed();
    }

    @Override
    public void onClose() {
        if (menuFile != null) {
            menuFile = null;
            return;
        }
        this.minecraft.gui.setScreen(parent);
    }
}