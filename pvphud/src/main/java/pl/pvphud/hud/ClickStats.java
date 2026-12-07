package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * CPS: każde kliknięcie zgłasza MouseMixin (zdarzenie myszy, nic nie ginie między klatkami).
 * Gdyby mixin nie zadziałał, liczymy zboczami stanu przycisku co klatkę (mniej dokładnie).
 */
public final class ClickStats {
    private ClickStats() {}

    private static final Deque<Long> LEFT = new ArrayDeque<>();
    private static final Deque<Long> RIGHT = new ArrayDeque<>();
    private static boolean pl, pr;
    private static boolean mixinWorks;

    /** Wołane z MouseMixin przy każdym wciśnięciu przycisku (wątek główny). */
    public static void press(int button) {
        mixinWorks = true;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen != null) return;
        long now = System.currentTimeMillis();
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) LEFT.addLast(now);
        else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) RIGHT.addLast(now);
    }

    public static void poll(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        long w = mc.getWindow().getHandle();
        boolean l = GLFW.glfwGetMouseButton(w, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(w, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if (!mixinWorks && mc.currentScreen == null) {
            if (l && !pl) LEFT.addLast(now);
            if (r && !pr) RIGHT.addLast(now);
        }
        pl = l;
        pr = r;
        while (!LEFT.isEmpty() && now - LEFT.peekFirst() > 1000) LEFT.pollFirst();
        while (!RIGHT.isEmpty() && now - RIGHT.peekFirst() > 1000) RIGHT.pollFirst();
    }

    public static int left() {
        return LEFT.size();
    }

    public static int right() {
        return RIGHT.size();
    }

    public static boolean leftDown() {
        return pl;
    }

    public static boolean rightDown() {
        return pr;
    }
}
