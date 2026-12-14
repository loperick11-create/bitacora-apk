package com.bitacora.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.media.AudioManager;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import android.util.Base64;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity implements RecognitionListener {
    private static final String API_KEY = "__SECRET_KEY__";
    private static final String URL_B64 = "aHR0cHM6Ly9nZW5lcmF0aXZlbGFuZ3VhZ2UuZ29vZ2xlYXBpcy5jb20vdjFiZXRhL21vZGVscy9nZW1pbmktMi41LWZsYXNoOmdlbmVyYXRlQ29udGVudA==";
    private TextView statusTxt, replyTxt, listTxt;
    private Button micBtn, clearBtn;
    private SharedPreferences prefs;
    private SpeechRecognizer recognizer;
    private Intent speechIntent;
    private TextToSpeech tts;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isListening = false, isSpeaking = false, orderMode = false;

    private Runnable ticker = new Runnable() {
        @Override public void run() { refreshList(); handler.postDelayed(this, 1000); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("bitacora_prefs", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B132B"));
        root.setPadding(45, 45, 45, 45);

        TextView title = new TextView(this);
        title.setText("Bitacora IA v17");
        title.setTextColor(Color.parseColor("#5BC0BE"));
        title.setTextSize(24);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, 24, 0, 24);
        row.setLayoutParams(rlp);

        micBtn = new Button(this);
        micBtn.setText("INICIANDO...");
        micBtn.setBackgroundColor(Color.parseColor("#D90429"));
        micBtn.setTextColor(Color.WHITE);
        micBtn.setTextSize(15);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, -2, 2.2f);
        b1.setMargins(0, 0, 12, 0);
        micBtn.setLayoutParams(b1);
        micBtn.setOnClickListener(v -> startListen());
        row.addView(micBtn);

        clearBtn = new Button(this);
        clearBtn.setText("BORRAR");
        clearBtn.setBackgroundColor(Color.parseColor("#3A506B"));
        clearBtn.setTextColor(Color.WHITE);
        clearBtn.setTextSize(14);
        clearBtn.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        clearBtn.setOnClickListener(v -> { clearAll(); speak("Listo, borre todos tus pendientes."); });
        row.addView(clearBtn);
        root.addView(row);

        statusTxt = new TextView(this);
        statusTxt.setTextColor(Color.WHITE);
        statusTxt.setTextSize(16);
        statusTxt.setTypeface(null, Typeface.BOLD);
        root.addView(statusTxt);

        replyTxt = new TextView(this);
        replyTxt.setTextColor(Color.parseColor("#A9BCD0"));
        replyTxt.setTextSize(14);
        replyTxt.setPadding(0, 8, 0, 22);
        root.addView(replyTxt);

        ScrollView scroll = new ScrollView(this);
        listTxt = new TextView(this);
        listTxt.setTextColor(Color.WHITE);
        listTxt.setTextSize(17);
        listTxt.setLineSpacing(8f, 1.15f);
        scroll.addView(listTxt);
        root.addView(scroll);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}
                : new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }

        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { isSpeaking = true; }
                    @Override public void onDone(String id) { isSpeaking = false; handler.postDelayed(() -> startListen(), 150); }
                    @Override public void onError(String id) { isSpeaking = false; handler.postDelayed(() -> startListen(), 150); }
                });
                String name = prefs.getString("user_name", "");
                if (name.isEmpty()) speak("Hola, soy Bitacora. Como te llamas?");
                else startListen();
            }
        });

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(this);
        speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
        refreshList();
    }

    private void setBtn(String txt, String hex) {
        handler.post(() -> { micBtn.setText(txt); micBtn.setBackgroundColor(Color.parseColor(hex)); });
    }

    private void startListen() {
        if (isSpeaking) return;
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0);
            recognizer.cancel();
            isListening = true;
            setBtn("ESCUCHANDO...", "#D90429");
            recognizer.startListening(speechIntent);
            handler.postDelayed(() -> {
                if (am != null) am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0);
            }, 250);
        } catch (Exception e) {
            isListening = false;
            handler.postDelayed(this::startListen, 500);
        }
    }

    private void speak(String text) {
        isSpeaking = true;
        isListening = false;
        try { recognizer.cancel(); } catch (Exception ignored) {}
        prefs.edit().putString("last_reply", text).apply();
        handler.post(() -> {
            setBtn("HABLANDO...", "#1D3557");
            replyTxt.setText("Bitacora: " + text);
            if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), "u_" + System.currentTimeMillis());
        });
    }

    @Override public void onResults(Bundle results) {
        isListening = false;
        if (isSpeaking) return;
        ArrayList<String> m = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (m == null || m.isEmpty() || m.get(0).trim().isEmpty()) {
            handler.postDelayed(this::startListen, 150);
            return;
        }
        String heard = m.get(0).trim();
        String name = prefs.getString("user_name", "");
        if (name.isEmpty()) {
            String cn = heard.replaceAll("(?i)(me llamo|soy|mi nombre es|hola|bitacora)", "").trim();
            if (cn.length() < 2) cn = "Erick";
            cn = cn.substring(0, 1).toUpperCase() + cn.substring(1);
            if (cn.equalsIgnoreCase("eric")) cn = "Erick";
            prefs.edit().putString("user_name", cn).apply();
            speak("Mucho gusto, " + cn + ". Di Bitacora cuando me necesites.");
            return;
        }
        if (!orderMode && !heard.toLowerCase().contains("bitacora") && !heard.toLowerCase().contains("bitácora")) {
            handler.postDelayed(this::startListen, 150);
            return;
        }
        String cmd = heard.replaceAll("(?i)bit[aá]cora[,.:;\\s]*", "").trim();
        if (cmd.isEmpty()) {
            orderMode = true;
            speak("Dime, " + name + ".");
            return;
        }
        orderMode = false;
        setBtn("PROCESANDO...", "#2B2D42");
        replyTxt.setText("Tu: " + cmd);
        askGemini(cmd, name);
    }
    private void askGemini(String heard, String name) {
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
                String prompt = "Asistente personal de " + name + ". Hora actual: " + nowInfo + ". Usuario dijo: " + heard + ". Pendientes: " + list.toString() +
                    " Responde SOLO JSON con claves accion (agregar, borrar_todo, borrar_uno, responder), tareas (lista de objetos con texto, aviso, segundos), id_borrar (int), respuesta (string).";

                String base = new String(Base64.decode(URL_B64, Base64.DEFAULT), "UTF-8");
                HttpURLConnection c = (HttpURLConnection) new URL(base).openConnection();
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                c.setRequestProperty("x-goog-api-key", API_KEY.trim());
                c.setDoOutput(true);
                JSONObject body = new JSONObject().put("contents", new JSONArray().put(
                    new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
                try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }

                int code = c.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
                BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                StringBuilder sb = new StringBuilder(); String l;
                while ((l = br.readLine()) != null) sb.append(l);
                br.close();

                if (code < 200 || code >= 300) {
                    String msg = "Error API (" + code + "): verifica tu clave AIzaSy en GEMINI_KEY.";
                    prefs.edit().putString("last_reply", msg).apply();
                    handler.post(() -> { replyTxt.setText(msg); startListen(); });
                    return;
                }
                String txt = new JSONObject(sb.toString()).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                txt = txt.substring(txt.indexOf("{"), txt.lastIndexOf("}") + 1);
                JSONObject ai = new JSONObject(txt);
                String acc = ai.optString("accion", "responder"), resp = ai.optString("respuesta", "Listo.");

                if ("agregar".equals(acc)) {
                    JSONArray arr = ai.optJSONArray("tareas");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject it = arr.getJSONObject(i);
                            String t = it.optString("texto", "").trim();
                            String av = it.optString("aviso", "Oye " + name + ", acuerdate de " + t).trim();
                            long seg = it.optLong("segundos", 0);
                            if (!t.isEmpty()) {
                                int id = (int) (System.currentTimeMillis() % 1000000) + i;
                                long due = seg > 0 ? System.currentTimeMillis() + (seg * 1000L) : 0;
                                tasks.put(new JSONObject().put("id", id).put("text", t).put("due_ms", due));
                                if (seg > 0) scheduleAlarm(id, av, seg);
                            }
                        }
                        prefs.edit().putString("tasks_json", tasks.toString()).apply();
                        handler.post(this::refreshList);
                    }
                    speak(resp);
                } else if ("borrar_todo".equals(acc)) { clearAll(); speak(resp); }
                else if ("borrar_uno".equals(acc)) { int tid = ai.optInt("id_borrar", -1); if (tid != -1) { cancelAlarm(tid); removeById(tid); } speak(resp); }
                else { speak(resp); }
            } catch (Exception e) { handler.post(() -> { replyTxt.setText("Error: " + e.getMessage()); startListen(); }); }
        }).start();
    }

    private void clearAll() {
        try {
            String emptyArr = "[" + "]";
            JSONArray tasks = new JSONArray(prefs.getString("tasks_json", emptyArr));
            for (int i = 0; i < tasks.length(); i++) cancelAlarm(tasks.getJSONObject(i).getInt("id"));
            prefs.edit().putString("tasks_json", emptyArr).apply();
            handler.post(this::refreshList);
        } catch (Exception ignored) {}
    }

    private void removeById(int id) {
        try {
            String emptyArr = "[" + "]";
            JSONArray tasks = new JSONArray(prefs.getString("tasks_json", emptyArr)), up = new JSONArray();
            for (int i = 0; i < tasks.length(); i++) if (tasks.getJSONObject(i).getInt("id") != id) up.put(tasks.getJSONObject(i));
            prefs.edit().putString("tasks_json", up.toString()).apply();
            handler.post(this::refreshList);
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

    private void refreshList() {
        String name = prefs.getString("user_name", "");
        statusTxt.setText(name.isEmpty() ? "Escuchando tu nombre..." : "Asistente de " + name + " - En guardia");
        replyTxt.setText("Bitacora: " + prefs.getString("last_reply", "Di Bitacora para hablar."));
        try {
            String emptyArr = "[" + "]";
            JSONArray arr = new JSONArray(prefs.getString("tasks_json", emptyArr)), active = new JSONArray();
            long now = System.currentTimeMillis();
            boolean changed = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i);
                long due = t.optLong("due_ms", 0);
                if (due > 0 && due <= now) changed = true; else active.put(t);
            }
            if (changed) prefs.edit().putString("tasks_json", active.toString()).apply();
            if (active.length() == 0) { listTxt.setText("Sin pendientes por ahora."); return; }
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < active.length(); i++) {
                JSONObject t = active.getJSONObject(i);
                out.append("- ").append(t.getString("text")).append("\n");
                long due = t.optLong("due_ms", 0);
                if (due > 0) {
                    long rem = (due - now) / 1000;
                    long d = rem / 86400, h = (rem % 86400) / 3600, m = (rem % 3600) / 60, s = rem % 60;
                    String clock = d > 0 ? String.format("%dd %02dh %02dm %02ds", d, h, m, s)
                        : (h > 0 ? String.format("%02dh %02dm %02ds", h, m, s) : String.format("%02dm %02ds", m, s));
                    out.append("  Tiempo: ").append(clock).append("\n");
                }
                out.append("\n");
            }
            listTxt.setText(out.toString());
        } catch (Exception ignored) {}
    }

    @Override public void onReadyForSpeech(Bundle p) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float r) {}
    @Override public void onBufferReceived(byte[] b) {}
    @Override public void onEndOfSpeech() { isListening = false; }
    @Override public void onError(int e) { isListening = false; if (!isSpeaking) handler.postDelayed(this::startListen, 200); }
    @Override public void onPartialResults(Bundle p) {}
    @Override public void onEvent(int t, Bundle p) {}
    @Override protected void onResume() { super.onResume(); handler.post(ticker); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(ticker); }
    @Override protected void onDestroy() { if (recognizer != null) recognizer.destroy(); if (tts != null) tts.shutdown(); super.onDestroy(); }
}
    @Override public void onResults(Bundle results) {
        isListening = false;
        if (isSpeaking) return;
        ArrayList<String> m = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (m == null || m.isEmpty() || m.get(0).trim().isEmpty()) {
            handler.postDelayed(this::startListen, 150);
            return;
        }
        String heard = m.get(0).trim();
        String name = prefs.getString("user_name", "");
        if (name.isEmpty()) {
            String cn = heard.replaceAll("(?i)(me llamo|soy|mi nombre es|hola|bitacora)", "").trim();
            if (cn.length() < 2) cn = "Erick";
            cn = cn.substring(0, 1).toUpperCase() + cn.substring(1);
            if (cn.equalsIgnoreCase("eric")) cn = "Erick";
            prefs.edit().putString("user_name", cn).apply();
            speak("Mucho gusto, " + cn + ". Di Bitacora cuando me necesites.");
            return;
        }
        if (!orderMode && !heard.toLowerCase().contains("bitacora") && !heard.toLowerCase().contains("bitácora")) {
            handler.postDelayed(this::startListen, 150);
            return;
        }
        String cmd = heard.replaceAll("(?i)bit[aá]cora[,.:;\\s]*", "").trim();
        if (cmd.isEmpty()) {
            orderMode = true;
            speak("Dime, " + name + ".");
            return;
        }
        orderMode = false;
        setBtn("PROCESANDO...", "#2B2D42");
        replyTxt.setText("Tu: " + cmd);
        askGemini(cmd, name);
    }

    private void askGemini(String heard, String name) {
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
                String prompt = "Asistente personal de " + name + ". Hora actual: " + nowInfo + ". Usuario dijo: " + heard + ". Pendientes: " + list.toString() +
                    " Responde SOLO JSON con claves accion (agregar, borrar_todo, borrar_uno, responder), tareas (lista de objetos con texto, aviso, segundos), id_borrar (int), respuesta (string).";
    private void clearAll() {
        try {
            String emptyArr = "[" + "]";
            JSONArray tasks = new JSONArray(prefs.getString("tasks_json", emptyArr));
            for (int i = 0; i < tasks.length(); i++) cancelAlarm(tasks.getJSONObject(i).getInt("id"));
            prefs.edit().putString("tasks_json", emptyArr).apply();
            handler.post(this::refreshList);
        } catch (Exception ignored) {}
    }

    private void removeById(int id) {
        try {
            String emptyArr = "[" + "]";
            JSONArray tasks = new JSONArray(prefs.getString("tasks_json", emptyArr)), up = new JSONArray();
            for (int i = 0; i < tasks.length(); i++) if (tasks.getJSONObject(i).getInt("id") != id) up.put(tasks.getJSONObject(i));
            prefs.edit().putString("tasks_json", up.toString()).apply();
            handler.post(this::refreshList);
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

    private void refreshList() {
        String name = prefs.getString("user_name", "");
        statusTxt.setText(name.isEmpty() ? "Escuchando tu nombre..." : "Asistente de " + name + " - En guardia");
        replyTxt.setText("Bitacora: " + prefs.getString("last_reply", "Di Bitacora para hablar."));
        try {
            String emptyArr = "[" + "]";
            JSONArray arr = new JSONArray(prefs.getString("tasks_json", emptyArr)), active = new JSONArray();
            long now = System.currentTimeMillis();
            boolean changed = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i);
                long due = t.optLong("due_ms", 0);
                if (due > 0 && due <= now) changed = true; else active.put(t);
            }
            if (changed) prefs.edit().putString("tasks_json", active.toString()).apply();
            if (active.length() == 0) { listTxt.setText("Sin pendientes por ahora."); return; }
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < active.length(); i++) {
                JSONObject t = active.getJSONObject(i);
                out.append("- ").append(t.getString("text")).append("\n");
                long due = t.optLong("due_ms", 0);
                if (due > 0) {
                    long rem = (due - now) / 1000;
                    long d = rem / 86400, h = (rem % 86400) / 3600, m = (rem % 3600) / 60, s = rem % 60;
                    String clock = d > 0 ? String.format("%dd %02dh %02dm %02ds", d, h, m, s)
                        : (h > 0 ? String.format("%02dh %02dm %02ds", h, m, s) : String.format("%02dm %02ds", m, s));
                    out.append("  Tiempo: ").append(clock).append("\n");
                }
                out.append("\n");
            }
            listTxt.setText(out.toString());
        } catch (Exception ignored) {}
    }

    @Override public void onReadyForSpeech(Bundle p) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float r) {}
    @Override public void onBufferReceived(byte[] b) {}
    @Override public void onEndOfSpeech() { isListening = false; }
    @Override public void onError(int e) { isListening = false; if (!isSpeaking) handler.postDelayed(this::startListen, 200); }
    @Override public void onPartialResults(Bundle p) {}
    @Override public void onEvent(int t, Bundle p) {}
    @Override protected void onResume() { super.onResume(); handler.post(ticker); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(ticker); }
    @Override protected void onDestroy() { if (recognizer != null) recognizer.destroy(); if (tts != null) tts.shutdown(); super.onDestroy(); }
}
