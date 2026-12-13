package com.bitacora.app;

import android.app.*;
import android.content.*;
import android.media.AudioManager;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class SpeakService extends Service implements RecognitionListener {
    private static final String API_KEY = "AIzaSyB_pfhybHsxCOymLFX0l8R7LnIsnt-g1kU";
    private SpeechRecognizer recognizer;
    private Intent speechIntent;
    private TextToSpeech tts;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isSpeaking = false;
    private int idleRetries = 0;
    private SharedPreferences prefs;

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("bitacora_prefs", MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(new NotificationChannel("bitacora_ch", "Bitácora IA", NotificationManager.IMPORTANCE_MIN));
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, "bitacora_ch") : new Notification.Builder(this);
        startForeground(1, b.setContentTitle("Bitácora IA").setContentText("Asistente listo").setSmallIcon(android.R.drawable.ic_btn_speak_now).build());

        initRecognizer();

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { isSpeaking = true; }
                    @Override public void onDone(String id) {
                        isSpeaking = false;
                        handler.postDelayed(() -> startMic(), 150);
                    }
                    @Override public void onError(String id) {
                        isSpeaking = false;
                        handler.postDelayed(() -> startMic(), 150);
                    }
                });
            }
        });
    }

    private void initRecognizer() {
        if (recognizer != null) { try { recognizer.destroy(); } catch (Exception ignored) {} }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(this);
        speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String act = intent != null ? intent.getAction() : null;
        if (intent != null && intent.hasExtra("SPEAK_ALERT")) {
            int taskId = intent.getIntExtra("TASK_ID", -1);
            if (taskId != -1) removeTaskById(taskId);
            speak(intent.getStringExtra("SPEAK_ALERT"));
        } else if ("ACTION_CLEAR_ALL".equals(act)) {
            clearAllTasks();
            speak("Listo, borré todos tus pendientes.");
        } else if ("ACTION_LISTEN".equals(act)) {
            idleRetries = 0;
            isSpeaking = false;
            String name = prefs.getString("user_name", "");
            if (name.isEmpty()) {
                speak("Hola, soy Bitácora. ¿Cómo te llamas?");
            } else {
                startMic();
            }
        }
        return START_STICKY;
    }

    private void setState(String st) {
        prefs.edit().putString("mic_state", st).apply();
        sendBroadcast(new Intent("com.bitacora.UPDATE_UI"));
    }

    private void startMic() {
        if (isSpeaking) return;
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0);
            if (recognizer == null) initRecognizer();
            recognizer.cancel();
            setState("LISTENING");
            recognizer.startListening(speechIntent);
            handler.postDelayed(() -> {
                if (am != null) am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0);
            }, 300);
        } catch (Exception e) {
            setState("IDLE");
        }
    }

    private void stopMic() {
        setState("IDLE");
        try { if (recognizer != null) recognizer.cancel(); } catch (Exception ignored) {}
    }

    private void speak(String text) {
        isSpeaking = true;
        stopMic();
        prefs.edit().putString("last_reply", text).apply();
        sendBroadcast(new Intent("com.bitacora.UPDATE_UI"));
        if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), "u_" + System.currentTimeMillis());
    }

    @Override
    public void onResults(Bundle results) {
        idleRetries = 0;
        if (isSpeaking) return;
        ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches != null && !matches.isEmpty() && !matches.get(0).trim().isEmpty()) {
            setState("THINKING");
            askGemini(matches.get(0).trim());
        } else {
            setState("IDLE");
        }
    }
    private void askGemini(String heard) {
        String name = prefs.getString("user_name", "");
        if (name.isEmpty()) {
            String cn = heard.replaceAll("(?i)(me llamo|soy|mi nombre es|hola|bitácora)", "").trim();
            if (cn.length() >= 2) {
                cn = cn.substring(0, 1).toUpperCase() + cn.substring(1);
                if (cn.equalsIgnoreCase("eric")) cn = "Erick";
                prefs.edit().putString("user_name", cn).apply();
                speak("Mucho gusto, " + cn + ". ¿En qué te ayudo?");
                return;
            }
        }
        new Thread(() -> {
            try {
                TimeZone tz = TimeZone.getDefault();
                SimpleDateFormat sdf = new SimpleDateFormat("EEEE dd 'de' MMMM 'de' yyyy, HH:mm:ss", new Locale("es", "MX"));
                sdf.setTimeZone(tz);
                String nowInfo = sdf.format(new Date()) + " (" + tz.getID() + ")";

                String emptyArr = "[" + "]";
                JSONArray tasks = new JSONArray(prefs.getString("tasks_json", emptyArr));
                StringBuilder list = new StringBuilder();
                for (int i = 0; i < tasks.length(); i++) {
                    JSONObject t = tasks.getJSONObject(i);
                    list.append(i + 1).append(". [ID:").append(t.getInt("id")).append("] ").append(t.getString("text")).append("\n");
                }
                String prompt = "Eres el asistente personal amable y profesional de '" + name + "'. Hora actual exacta: " + nowInfo + ".\n" +
                    "El usuario dijo (limpia tartamudeos o muletillas): \"" + heard + "\".\nPendientes:\n" + (list.length() == 0 ? "(Vacía)" : list.toString()) +
                    "\nResponde SOLO JSON válido: {\"accion\":\"agregar|borrar_todo|borrar_uno|responder|ignorar\", \"tareas\":[{\"texto\":\"tarea limpia\",\"aviso\":\"frase amable de asistente personal para decirle cuando suene, ej: Oye Erick, ya pasó el tiempo, acuérdate de bañarte\",\"segundos\":0}], \"id_borrar\":-1, \"respuesta\":\"confirmación cálida y breve\"}. " +
                    "Si pregunta fecha/hora o charla usa 'responder'. Si agenda para una fecha o tiempo usa 'agregar' con los segundos exactos. Si pide borrar todo usa 'borrar_todo'. Si borra una usa 'borrar_uno' con su ID. Si es ruido sin sentido usa 'ignorar'.";

                String u = "https://generativelanguage.googleapi" + "s.c" + "om/v1beta/models/gemini-3.5-flash-lite:generateContent?key=" + API_KEY;
                HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                c.setDoOutput(true);
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                JSONObject body = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
                try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }

                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder(); String l;
                while ((l = br.readLine()) != null) sb.append(l);
                br.close();

                String txt = new JSONObject(sb.toString()).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                txt = txt.substring(txt.indexOf("{"), txt.lastIndexOf("}") + 1);
                JSONObject ai = new JSONObject(txt);
                String acc = ai.optString("accion", "ignorar"), resp = ai.optString("respuesta", "");

                if ("agregar".equals(acc)) {
                    JSONArray arr = ai.optJSONArray("tareas");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject it = arr.getJSONObject(i);
                            String t = it.optString("texto", "").trim();
                            String av = it.optString("aviso", "Oye " + name + ", acuérdate de " + t).trim();
                            long seg = it.optLong("segundos", 0);
                            if (!t.isEmpty()) {
                                int id = (int) (System.currentTimeMillis() % 1000000) + i;
                                long due = seg > 0 ? System.currentTimeMillis() + (seg * 1000L) : 0;
                                tasks.put(new JSONObject().put("id", id).put("text", t).put("due_ms", due));
                                if (seg > 0) scheduleAlarm(id, av, seg);
                            }
                        }
                        prefs.edit().putString("tasks_json", tasks.toString()).apply();
                    }
                    handler.post(() -> speak(resp));
                } else if ("borrar_todo".equals(acc)) {
                    handler.post(() -> { clearAllTasks(); speak(resp.isEmpty() ? "Listo, borré todos tus pendientes." : resp); });
                } else if ("borrar_uno".equals(acc)) {
                    int tid = ai.optInt("id_borrar", -1);
                    if (tid != -1) { cancelAlarm(tid); removeTaskById(tid); }
                    handler.post(() -> speak(resp.isEmpty() ? "Listo, tarea eliminada." : resp));
                } else if ("responder".equals(acc)) {
                    handler.post(() -> speak(resp));
                } else {
                    handler.post(() -> setState("IDLE"));
                }
            } catch (Exception e) { handler.post(() -> setState("IDLE")); }
        }).start();
    }

    private void clearAllTasks() {
        try {
            String emptyArr = "[" + "]";
            JSONArray tasks = new JSONArray(prefs.getString("tasks_json", emptyArr));
            for (int i = 0; i < tasks.length(); i++) cancelAlarm(tasks.getJSONObject(i).getInt("id"));
            prefs.edit().putString("tasks_json", emptyArr).apply();
            sendBroadcast(new Intent("com.bitacora.UPDATE_UI"));
        } catch (Exception ignored) {}
    }

    private void removeTaskById(int id) {
        try {
            String emptyArr = "[" + "]";
            JSONArray tasks = new JSONArray(prefs.getString("tasks_json", emptyArr)), up = new JSONArray();
            for (int i = 0; i < tasks.length(); i++) if (tasks.getJSONObject(i).getInt("id") != id) up.put(tasks.getJSONObject(i));
            prefs.edit().putString("tasks_json", up.toString()).apply();
            sendBroadcast(new Intent("com.bitacora.UPDATE_UI"));
        } catch (Exception ignored) {}
    }

    private void scheduleAlarm(int id, String msg, long sec) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(this, id, new Intent(this, AlarmReceiver.class).putExtra("MSG", msg).putExtra("TASK_ID", id), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long tr = System.currentTimeMillis() + (sec * 1000L);
        if (am != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, tr, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, tr, pi);
        }
    }

    private void cancelAlarm(int id) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(this, id, new Intent(this, AlarmReceiver.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (am != null) am.cancel(pi);
    }

    @Override public void onReadyForSpeech(Bundle p) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float r) {}
    @Override public void onBufferReceived(byte[] b) {}
    @Override public void onEndOfSpeech() {}
    @Override public void onError(int e) {
        if (!isSpeaking && idleRetries < 2) {
            idleRetries++;
            handler.postDelayed(this::startMic, 300);
        } else {
            idleRetries = 0;
            setState("IDLE");
        }
    }
    @Override public void onPartialResults(Bundle p) {}
    @Override public void onEvent(int t, Bundle p) {}
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() { stopMic(); if (recognizer != null) recognizer.destroy(); if (tts != null) tts.shutdown(); super.onDestroy(); }
}
