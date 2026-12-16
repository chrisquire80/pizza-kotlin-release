package app.pizza.coach;

/** Callback dal codice nativo (Telegram, aggiornamenti) verso la UI Compose. */
public final class NativeEvents {
    public interface Listener {
        void onJs(String fn, String json);
    }

    private static volatile Listener listener;

    private NativeEvents() {}

    public static void setListener(Listener l) { listener = l; }

    public static void notifyJs(String fn, String json) {
        Listener l = listener;
        if (l != null && fn != null) l.onJs(fn, json);
    }
}
