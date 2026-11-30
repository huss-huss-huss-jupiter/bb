package pl.bbingame;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class BBClient implements ClientModInitializer {
    private static Project project;
    private static boolean prev;

    public static Project project() {
        if (project == null) {
            Project p = ProjectIO.loadAutosave();
            project = p != null ? p : Project.starter();
        }
        return project;
    }

    @Override
    public void onInitializeClient() {
        // przycisk dla telefonów (PojavLauncher) i osób bez klawiatury: menu pauzy i ekran tytułowy
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof GameMenuScreen || screen instanceof TitleScreen) {
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("Blockbench"),
                        b -> client.setScreen(new EditorScreen())).dimensions(4, 4, 80, 20).build());
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("Przedmioty"),
                        b -> client.setScreen(new ItemsScreen())).dimensions(88, 4, 80, 20).build());
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            long w = mc.getWindow().getHandle();
            boolean down = InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_RIGHT_CONTROL)
                    && InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_U);
            if (down && !prev && !(mc.currentScreen instanceof EditorScreen) && !(mc.currentScreen instanceof ChatScreen)) {
                mc.setScreen(new EditorScreen());
            }
            prev = down;
        });
    }
}
