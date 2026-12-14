package com.bitacora.app;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.speech.tts.TextToSpeech;
import java.util.Locale;

public class AlarmReceiver extends BroadcastReceiver {
    private static TextToSpeech tts;
    @Override
    public void onReceive(Context ctx, Intent intent) {
        final PendingResult pr = goAsync();
        try {
            String msg = intent.getStringExtra("MSG");
            if (msg == null || msg.isEmpty()) msg = "Tienes un recordatorio pendiente";
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aura:alarm");
            wl.acquire(15000);
            try {
                Ringtone r = RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
                if (r != null) { r.play(); new Handler(Looper.getMainLooper()).postDelayed(r::stop, 3000); }
            } catch (Throwable ignored) {}
            final String say = "Atención Erick, " + msg;
            tts = new TextToSpeech(ctx.getApplicationContext(), st -> {
                try {
                    if (st == TextToSpeech.SUCCESS) {
                        tts.setLanguage(new Locale("es", "MX"));
                        tts.speak(say, TextToSpeech.QUEUE_FLUSH, null, "aura_id");
                    }
                } catch (Throwable ignored) {}
            });
            new Handler(Looper.getMainLooper()).postDelayed(() -> { try { pr.finish(); } catch (Throwable ignored) {} }, 12000);
        } catch (Throwable t) { try { pr.finish(); } catch (Throwable ignored) {} }
    }
}
