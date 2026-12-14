package com.bitacora.app;
import android.app.*;
import android.content.*;
import android.media.RingtoneManager;
import android.os.*;
import android.speech.tts.TextToSpeech;
import java.util.Locale;

public class AlarmReceiver extends BroadcastReceiver {
    private static TextToSpeech tts;
    @Override
    public void onReceive(Context ctx, Intent intent) {
        String msg = intent.getStringExtra("MSG");
        if (msg == null || msg.isEmpty()) msg = "Tienes un recordatorio pendiente";
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aura:alarm");
        wl.acquire(15000);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("aura_alarm", "Alertas AURA", NotificationManager.IMPORTANCE_HIGH);
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(ctx, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, "aura_alarm") : new Notification.Builder(ctx);
        nm.notify((int) System.currentTimeMillis(), nb.setContentTitle("AURA AI • Recordatorio")
            .setContentText(msg).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setContentIntent(pi).setAutoCancel(true).build());
        final String say = "Atención Erick, " + msg;
        tts = new TextToSpeech(ctx.getApplicationContext(), st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                tts.speak(say, TextToSpeech.QUEUE_FLUSH, null, "aura_id");
            }
        });
    }
}
