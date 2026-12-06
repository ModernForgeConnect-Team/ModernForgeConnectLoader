package github.com.gengyoubo.mfcl.bridge;

/**
 * The LWJGL 2 keyboard event that old code is currently handling. In 1.7.10, FML fired one KeyInputEvent per
 * Keyboard.next() event, and handlers (HBM's keybinds, for example) read getEventKey()/getEventKeyState() to learn
 * which key changed and whether it went down or up. Outside such an event there is none: key 0, not pressed.
 */
public final class LegacyKeyboard {
    private static int eventKey;
    private static boolean eventState;
    private LegacyKeyboard() { }

    /** A key change in old Keyboard key codes: {@code down} is true for a press, false for a release. */
    public record Event(int key, boolean down) { }

    /** Runs {@code action} while {@code event} is the current keyboard event, then clears it. */
    public static synchronized void during(Event event, Runnable action) {
        eventKey = event.key(); eventState = event.down();
        try { action.run(); }
        finally { eventKey = 0; eventState = false; }
    }
    public static synchronized int eventKey() { return eventKey; }
    public static synchronized boolean eventKeyState() { return eventState; }
}
