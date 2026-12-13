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
import android.text.Html;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity implements RecognitionListener {
    private static final String API_KEY = "AIzaSyB_pfhybHsxCOymLFX0l8R7LnIsnt-g1kU";
    private TextView statusTxt, replyTxt, listTxt;
    private Button micBtn, clearBtn;
    private SharedPreferences prefs;
    private SpeechRecognizer recognizer;
    private Intent speechIntent;
    private TextToSpeech tts;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean guardActive = false, isSpeaking = false, awaitingCmd = false;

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
        title.setText("Bitácora IA • v7.1");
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
        micBtn.setText("🎙️ ACTIVAR GUARDIA");
        micBtn.setBackgroundColor(Color.parseColor("#1C7C54"));
        micBtn.setTextColor(Color.WHITE);
        micBtn.setTextSize(15);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, -2, 2f);
        b1.setMargins(0, 0, 12, 0);
        micBtn.setLayoutParams(b1);
        micBtn.setOnClickListener(v -> toggleGuard());
        row.addView(micBtn);

        clearBtn = new Button(this);
        clearBtn.setText("🗑️ BORRAR");
        clearBtn.setBackgroundColor(Color.parseColor("#3A506B"));
        clearBtn.setTextColor(Color.WHITE);
        clearBtn.setTextSize(14);
        clearBtn.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        clearBtn.setOnClickListener(v -> { clearAll(); speak("Listo, borré todos tus pendientes."); });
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
                    @Override public void onDone(String id) { isSpeaking = false; if (guardActive) handler.postDelayed(() -> listenNow(), 120); }
                    @Override public void onError(String id) { isSpeaking = false; if (guardActive) handler.postDelayed(() -> listenNow(), 120); }
                });
            }
        });

        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(this);
        speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");

        
        refreshList();
    }
    private void toggleGuard() {
        guardActive = !guardActive;
        if (guardActive) { Intent bg = new Intent(this, SpeakService.class); if (Build.VERSION.SDK_INT >= 26) startForegroundService(bg); else startService(bg);
            String name = prefs.getString("user_name", "");
            if (name.isEmpty()) speak("Hola, soy Bitácora. ¿Cómo te llamas?");
            else { setBtn(awaitingCmd ? "🔴 TE ESCUCHO..." : "👂 DI \"BITÁCORA\"...", awaitingCmd ? "#D90429" : "#0077B6"); listenNow(); }
        } else {
            try { recognizer.cancel(); } catch (Exception ignored) {}
            setBtn("🎙️ ACTIVAR GUARDIA", "#1C7C54");
        }
    }

    private void setBtn(String txt, String hex) {
        handler.post(() -> { micBtn.setText(txt); micBtn.setBackgroundColor(Color.parseColor(hex)); });
    }

    private void listenNow() {
        if (!guardActive || isSpeaking) return;
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0);
            recognizer.cancel();
            setBtn(awaitingCmd ? "🔴 TE ESCUCHO..." : "👂 DI \"BITÁCORA\"...", awaitingCmd ? "#D90429" : "#0077B6");
            recognizer.startListening(speechIntent);
            handler.postDelayed(() -> { if (am != null) am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0); }, 250);
        } catch (Exception e) { handler.postDelayed(this::listenNow, 400); }
    }

    private void speak(String text) {
        isSpeaking = true;
        try { recognizer.cancel(); } catch (Exception ignored) {}
        prefs.edit().putString("last_reply", text).apply();
        handler.post(() -> {
            setBtn("🔊 HABLANDO...", "#1D3557");
            replyTxt.setText("Bitácora: " + text);
            if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), "u_" + System.currentTimeMillis());
        });
    }

    @Override public void onResults(Bundle results) {
        if (isSpeaking) return;
        ArrayList<String> m = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (m != null && !m.isEmpty() && !m.get(0).trim().isEmpty()) {
            String heard = m.get(0).trim();
            String low = heard.toLowerCase();
            boolean hasName = !prefs.getString("user_name", "").isEmpty();
            if (!hasName || awaitingCmd || low.contains("bitácora") || low.contains("bitacora")) {
                String cleanCmd = heard.replaceAll("(?i)bit[áa]cora[,.:;\\s]*", "").trim();
                if (cleanCmd.isEmpty() && hasName) {
                    awaitingCmd = true;
                    speak("Dime, " + prefs.getString("user_name", "") + ".");
                } else {
                    awaitingCmd = false;
                    setBtn("⏳ PENSANDO...", "#2B2D42");
                    replyTxt.setText("Tú: " + (cleanCmd.isEmpty() ? heard : cleanCmd));
                    askGemini(cleanCmd.isEmpty() ? heard : cleanCmd);
                }
            } else if (guardActive) {
                handler.postDelayed(this::listenNow, 150);
            }
        } else if (guardActive) handler.postDelayed(this::listenNow, 150);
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
                String prompt = "Asistente personal amable de '" + name + "'. Hora actual: " + nowInfo + ".\n" +
                    "Usuario dijo (limpia tartamudeos): \"" + heard + "\".\nPendientes:\n" + (list.length() == 0 ? "(Vacía)" : list.toString()) +
                    "\nResponde SOLO JSON: {\"accion\":\"agregar|borrar_todo|borrar_uno|responder|ignorar\", \"tareas\":[{\"texto\":\"tarea limpia\",\"aviso\":\"frase amable de asistente al sonar, ej: Oye Erick, ya pasó el tiempo, acuérdate de bañarte\",\"segundos\":0}], \"id_borrar\":-1, \"respuesta\":\"confirmación cálida\"}.";

                String u = new String(android.util.Base64.decode("aHR0cHM6Ly9nZW5lcmF0aXZlbGFuZ3VhZ2UuZ29vZ2xlYXBpcy5jb20vdjFiZXRhL21vZGVscy9nZW1pbmktMi41LWZsYXNoOmdlbmVyYXRlQ29udGVudD9rZXk9", android.util.Base64.DEFAULT)) + API_KEY;
                HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                c.setRequestMethod("POST"); c.setRequestProperty("Content-Type", "application/json; charset=UTF-8"); c.setRequestProperty("Referer", "https://surge.sh"); c.setDoOutput(true);
                JSONObject body = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
                try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }

                int code = c.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
                BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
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
                    speak(resp);
                } else if ("borrar_todo".equals(acc)) {
                    clearAll();
                    speak(resp.isEmpty() ? "Listo, borré todos tus pendientes." : resp);
                } else if ("borrar_uno".equals(acc)) {
                    int tid = ai.optInt("id_borrar", -1);
                    if (tid != -1) { cancelAlarm(tid); removeById(tid); }
                    speak(resp.isEmpty() ? "Listo, tarea eliminada." : resp);
                } else if ("responder".equals(acc)) {
                    speak(resp);
                } else if (guardActive) handler.postDelayed(this::listenNow, 150);
            } catch (Exception e) { handler.post(() -> replyTxt.setText("Error IA: " + e.getMessage())); if (guardActive) handler.postDelayed(this::listenNow, 800); }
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
        statusTxt.setText(name.isEmpty() ? "Toca Activar Guardia para iniciar" : "Asistente de " + name + " • En línea");
        replyTxt.setText("Bitácora: " + prefs.getString("last_reply", "Listo para escucharte."));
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
            StringBuilder html = new StringBuilder();
            for (int i = 0; i < active.length(); i++) {
                JSONObject t = active.getJSONObject(i);
                html.append("• <b>").append(t.getString("text")).append("</b>");
                long due = t.optLong("due_ms", 0);
                if (due > 0) {
                    long rem = (due - now) / 1000;
                    long d = rem / 86400, h = (rem % 86400) / 3600, m = (rem % 3600) / 60, s = rem % 60;
                    String clock = d > 0 ? String.format("%dd %02dh %02dm %02ds", d, h, m, s)
                        : (h > 0 ? String.format("%02dh %02dm %02ds", h, m, s) : String.format("%02dm %02ds", m, s));
                    html.append("<br><small><font color='#5BC0BE'>&nbsp;&nbsp;⏱ ").append(clock).append("</font></small>");
                }
                html.append("<br><br>");
            }
            listTxt.setText(Html.fromHtml(html.toString()));
        } catch (Exception ignored) {}
    }

    @Override public void onReadyForSpeech(Bundle p) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float r) {}
    @Override public void onBufferReceived(byte[] b) {}
    @Override public void onEndOfSpeech() {}
    @Override public void onError(int e) { if (guardActive && !isSpeaking) handler.postDelayed(this::listenNow, 250); }
    @Override public void onPartialResults(Bundle p) {}
    @Override public void onEvent(int t, Bundle p) {}
    @Override protected void onResume() { super.onResume(); handler.post(ticker); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(ticker); }
    @Override protected void onDestroy() { if (recognizer != null) recognizer.destroy(); if (tts != null) tts.shutdown(); super.onDestroy(); }
}
