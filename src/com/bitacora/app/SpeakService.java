package com.bitacora.app;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.tts.*;
import org.json.*;
import java.util.*;

public class SpeakService extends Service {
    private TextToSpeech tts;
    private String pendingMsg = null;

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(new NotificationChannel("bitacora_ch", "Bitácora Alarmas", NotificationManager.IMPORTANCE_MIN));
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, "bitacora_ch") : new Notification.Builder(this);
        startForeground(1, b.setContentTitle("Bitácora IA").setContentText("Alarmas activas").setSmallIcon(android.R.drawable.ic_btn_speak_now).build());
        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                if (pendingMsg != null) { tts.speak(pendingMsg, TextToSpeech.QUEUE_FLUSH, new Bundle(), "al"); pendingMsg = null; }
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.hasExtra("SPEAK_ALERT")) {
            String msg = intent.getStringExtra("SPEAK_ALERT");
            int tid = intent.getIntExtra("TASK_ID", -1);
            if (tid != -1) {
                try {
                    SharedPreferences p = getSharedPreferences("bitacora_prefs", MODE_PRIVATE);
                    String emptyArr = "[" + "]";
                    JSONArray tasks = new JSONArray(p.getString("tasks_json", emptyArr)), up = new JSONArray();
                    for (int i = 0; i < tasks.length(); i++) if (tasks.getJSONObject(i).getInt("id") != tid) up.put(tasks.getJSONObject(i));
                    p.edit().putString("tasks_json", up.toString()).apply();
                } catch (Exception ignored) {}
            }
            if (tts != null) tts.speak(msg, TextToSpeech.QUEUE_FLUSH, new Bundle(), "al");
            else pendingMsg = msg;
        }
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() { if (tts != null) tts.shutdown(); super.onDestroy(); }
}
