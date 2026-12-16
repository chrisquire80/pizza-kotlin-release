package app.pizza.coach;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;

final class SoundPlayer {
    private SoundPlayer() {}

    static void play(Context ctx, String mode, float vol, final Runnable onDone) {
        int res = "beep".equals(mode) ? R.raw.timer_beep : R.raw.timer_tapping;
        final AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        final AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs).build();
        try { if (am != null) am.requestAudioFocus(req); } catch (Exception ignored) {}
        try {
            MediaPlayer mp = MediaPlayer.create(ctx.getApplicationContext(), res);
            if (mp == null) { if (onDone != null) onDone.run(); return; }
            float v = Math.max(0.2f, Math.min(1f, vol));
            mp.setVolume(v, v);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p) {
                    try { p.release(); } catch (Exception ignored) {}
                    try { if (am != null) am.abandonAudioFocusRequest(req); } catch (Exception ignored) {}
                    if (onDone != null) onDone.run();
                }
            });
            mp.start();
        } catch (Exception e) {
            if (onDone != null) onDone.run();
        }
    }
}
