package com.bitacora.app;
import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.tts.*;
import java.util.*;

public class SpeakService extends Service implements TextToSpeech.OnInitListener {
    private TextToSpeech tts;
    private String msg = "";

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        msg = intent != null ? intent.getStringExtra("msg") : "";
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("bitacora_ch", "Bitácora Avisos", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }
        Notification n = new Notification.Builder(this, "bitacora_ch")
            .setContentTitle("Bitácora")
            .setContentText(msg)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build();
        startForeground(101, n);
        tts = new TextToSpeech(this, this);
        return START_NOT_STICKY;
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS && msg != null && !msg.isEmpty()) {
            tts.setLanguage(new Locale("es", "MX"));
            tts.setSpeechRate(0.95f);
            tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "utt1");
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() { stopSelf(); } }, Math.max(4000, msg.length() * 95L));
        } else {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
