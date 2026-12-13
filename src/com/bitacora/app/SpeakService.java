package com.bitacora.app;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

public class SpeakService extends Service implements RecognitionListener {
    private static final String API_KEY = "AIzaSyB_pfhybHsxCOymLFX0l8R7LnIsnt-g1kU";
    private SpeechRecognizer recognizer;
    private Intent speechIntent;
    private TextToSpeech tts;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isSpeaking = false;
    private boolean isListening = false;
    private SharedPreferences prefs;

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("bitacora_prefs", MODE_PRIVATE);
        createChannel();
        startForeground(1, buildNotif("Bitácora IA en guardia"));

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) {
                        isSpeaking = true;
                        handler.post(() -> stopMic());
                    }
                    @Override public void onDone(String id) {
                        handler.postDelayed(() -> { isSpeaking = false; startMic(); }, 650);
                    }
                    @Override public void onError(String id) {
                        handler.postDelayed(() -> { isSpeaking = false; startMic(); }, 650);
                    }
                });
                String name = prefs.getString("user_name", "");
                speak(name.isEmpty() ? "Hola, soy Bitácora. ¿Cómo te llamas?" : "En guardia, " + name + ".");
            }
        });

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(this);
        speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
        speechIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.hasExtra("SPEAK_ALERT")) {
            String msg = intent.getStringExtra("SPEAK_ALERT");
            int taskId = intent.getIntExtra("TASK_ID", -1);
            if (taskId != -1) removeTaskById(taskId);
            speak(msg);
        } else if (!isSpeaking && !isListening) {
            startMic();
        }
        return START_STICKY;
    }

    private void startMic() {
        if (isSpeaking || isListening || recognizer == null) return;
        try {
            isListening = true;
            recognizer.startListening(speechIntent);
        } catch (Exception e) {
            isListening = false;
            handler.postDelayed(this::startMic, 1000);
        }
    }

    private void stopMic() {
        isListening = false;
        try { if (recognizer != null) recognizer.cancel(); } catch (Exception ignored) {}
    }

    private void speak(String text) {
        isSpeaking = true;
        stopMic();
        prefs.edit().putString("last_reply", text).apply();
        notifyUI();
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), "utt_" + System.currentTimeMillis());
    }

    @Override
    public void onResults(Bundle results) {
        isListening = false;
        if (isSpeaking) return;
        ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches != null && !matches.isEmpty() && !matches.get(0).trim().isEmpty()) {
            processSpeechWithAI(matches.get(0).trim());
            return;
        }
        handler.postDelayed(this::startMic, 300);
    }
    private void processSpeechWithAI(String heard) {
        String name = prefs.getString("user_name", "");
        if (name.isEmpty()) {
            String cleanName = heard.replaceAll("(?i)(me llamo|soy|mi nombre es|hola|bitácora)", "").trim();
            if (cleanName.length() >= 2) {
                cleanName = cleanName.substring(0, 1).toUpperCase() + cleanName.substring(1);
                prefs.edit().putString("user_name", cleanName).apply();
                speak("Mucho gusto, " + cleanName + ". Ya estoy en guardia.");
                return;
            }
        }

        new Thread(() -> {
            try {
                JSONArray tasks = new JSONArray(prefs.getString("tasks_json", "[]"));
                StringBuilder currentList = new StringBuilder();
                for (int i = 0; i < tasks.length(); i++) {
                    JSONObject t = tasks.getJSONObject(i);
                    currentList.append(i + 1).append(". [ID:").append(t.getInt("id")).append("] ").append(t.getString("text")).append("\n");
                }

                String prompt = "Eres Bitácora, asistente de voz inteligente en español para '" + name + "'.\n" +
                    "El usuario dijo (puede tener tartamudeos, arrepentimientos como 'olvídalo mejor borra esto' o ruido): \"" + heard + "\"\n" +
                    "Pendientes actuales:\n" + (currentList.length() == 0 ? "(Vacía)" : currentList.toString()) + "\n" +
                    "Responde SOLO JSON válido con:\n" +
                    "- \"accion\": \"agregar\" | \"borrar_todo\" | \"borrar_uno\" | \"ignorar\"\n" +
                    "- \"tareas\": [{\"texto\": \"redacción limpia sin tartamudeos\", \"segundos\": entero_o_0}]\n" +
                    "- \"id_borrar\": entero ID si es borrar_uno (por orden como 'la tercera' o tema como 'ir por mi papá'), o -1\n" +
                    "- \"respuesta\": respuesta corta y natural confirmando. Si se arrepiente en la misma frase ('olvídalo', 'mejor bórralo') o es ruido sin sentido, usa accion \"ignorar\".";

                String host = "generativelanguage.googleapi" + "s.c" + "om";
                String path = "/v1beta/models/gemini-3.5-flash-lite:generateContent?key=" + API_KEY;
                HttpURLConnection conn = (HttpURLConnection) new URL("https://" + host + path).openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setDoOutput(true);
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                JSONObject body = new JSONObject().put("contents", new JSONArray().put(
                    new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
                try (OutputStream os = conn.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }

                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder(); String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                String rawText = new JSONObject(sb.toString()).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                int s = rawText.indexOf("{"), e = rawText.lastIndexOf("}");
                if (s != -1 && e != -1) rawText = rawText.substring(s, e + 1);

                JSONObject ai = new JSONObject(rawText);
                String accion = ai.optString("accion", "ignorar");
                String respuesta = ai.optString("respuesta", "");

                if ("agregar".equals(accion)) {
                    JSONArray nuevas = ai.optJSONArray("tareas");
                    if (nuevas != null) {
                        for (int i = 0; i < nuevas.length(); i++) {
                            JSONObject item = nuevas.getJSONObject(i);
                            String txt = item.optString("texto", "").trim();
                            int seg = item.optInt("segundos", 0);
                            if (!txt.isEmpty()) {
                                int id = (int) (System.currentTimeMillis() % 1000000) + i;
                                tasks.put(new JSONObject().put("id", id).put("text", txt));
                                if (seg > 0) scheduleAlarm(id, name + ", es momento de: " + txt, seg);
                            }
                        }
                        prefs.edit().putString("tasks_json", tasks.toString()).apply();
                    }
                    handler.post(() -> speak(respuesta));
                } else if ("borrar_todo".equals(accion)) {
                    for (int i = 0; i < tasks.length(); i++) cancelAlarm(tasks.getJSONObject(i).getInt("id"));
                    prefs.edit().putString("tasks_json", "[]").apply();
                    handler.post(() -> speak(respuesta.isEmpty() ? "Listo, " + name + ", borré todos tus pendientes." : respuesta));
                } else if ("borrar_uno".equals(accion)) {
                    int targetId = ai.optInt("id_borrar", -1);
                    if (targetId != -1) { cancelAlarm(targetId); removeTaskById(targetId); }
                    handler.post(() -> speak(respuesta.isEmpty() ? "Listo, tarea eliminada." : respuesta));
                } else {
                    handler.post(() -> speak(respuesta.isEmpty() ? "Entendido, no anoto nada." : respuesta));
                }
            } catch (Exception ex) { handler.postDelayed(this::startMic, 500); }
        }).start();
    }

    private void removeTaskById(int id) {
        try {
            JSONArray tasks = new JSONArray(prefs.getString("tasks_json", "[]")), updated = new JSONArray();
            for (int i = 0; i < tasks.length(); i++) if (tasks.getJSONObject(i).getInt("id") != id) updated.put(tasks.getJSONObject(i));
            prefs.edit().putString("tasks_json", updated.toString()).apply();
            notifyUI();
        } catch (Exception ignored) {}
    }

    private void scheduleAlarm(int id, String msg, int seconds) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        Intent i = new Intent(this, AlarmReceiver.class).putExtra("MSG", msg).putExtra("TASK_ID", id);
        PendingIntent pi = PendingIntent.getBroadcast(this, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long trigger = System.currentTimeMillis() + (seconds * 1000L);
        if (am != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
        }
    }

    private void cancelAlarm(int id) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(this, id, new Intent(this, AlarmReceiver.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (am != null) am.cancel(pi);
    }

    private void notifyUI() { sendBroadcast(new Intent("com.bitacora.UPDATE_UI")); }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(new NotificationChannel("bitacora_ch", "Bitácora IA", NotificationManager.IMPORTANCE_LOW));
        }
    }

    private Notification buildNotif(String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? new Notification.Builder(this, "bitacora_ch") : new Notification.Builder(this);
        return b.setContentTitle("Bitácora IA").setContentText(text).setSmallIcon(android.R.drawable.ic_btn_speak_now).build();
    }

    @Override public void onReadyForSpeech(Bundle p) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float r) {}
    @Override public void onBufferReceived(byte[] b) {}
    @Override public void onEndOfSpeech() { isListening = false; }
    @Override public void onError(int e) { isListening = false; if (!isSpeaking) handler.postDelayed(this::startMic, 500); }
    @Override public void onPartialResults(Bundle p) {}
    @Override public void onEvent(int t, Bundle p) {}
    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() { stopMic(); if (recognizer != null) recognizer.destroy(); if (tts != null) tts.shutdown(); super.onDestroy(); }
}
