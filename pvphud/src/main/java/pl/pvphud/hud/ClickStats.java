package pl.pvphud.hud;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Deque;

/** CPS: liczy kliknięcia myszy z ostatniej sekundy (tylko odczyt stanu przycisków, bez ingerencji w grę). */
public final class ClickStats {
    private ClickStats() {}

    private static final Deque<Long> LEFT = new ArrayDeque<>();
    private static final Deque<Long> RIGHT = new ArrayDeque<>();
    private static boolean pl, pr;

    public static void poll(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        long w = mc.getWindow().getHandle();
        boolean l = GLFW.glfwGetMouseButton(w, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(w, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
        if (mc.currentScreen == null) {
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
