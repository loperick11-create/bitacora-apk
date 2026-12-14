package com.bitacora.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import android.util.Base64;
import android.view.Gravity;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity implements RecognitionListener {
    private static final String API_KEY = "__SECRET_KEY__";
    private static final String URL_B64 = "aHR0cHM6Ly9nZW5lcmF0aXZlbGFuZ3VhZ2UuZ29vZ2xlYXBpcy5jb20vdjFiZXRhL21vZGVscy9nZW1pbmktMy41LWZsYXNoLWxpdGU6Z2VuZXJhdGVDb250ZW50P2tleT0=";
    private TextView statusTxt, replyTxt, badgeTxt;
    private Button micBtn, clearBtn;
    private LinearLayout cardsBox;
    private SharedPreferences prefs;
    private SpeechRecognizer recognizer;
    private Intent speechIntent;
    private TextToSpeech tts;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isListening = false, isSpeaking = false, orderMode = false, isPaused = false;

    private Runnable ticker = new Runnable() {
        @Override public void run() { refreshList(); handler.postDelayed(this, 1000); }
    };

    private GradientDrawable pill(int c1, int c2, int stroke, int rad) {
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{c1, c2});
        gd.setCornerRadius(rad);
        if (stroke != 0) gd.setStroke(3, stroke);
        return gd;
    }
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("bitacora_prefs", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#060913"));
        root.setPadding(44, 48, 44, 36);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("AURA");
        title.setTextColor(Color.parseColor("#00F5D4"));
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        header.addView(title);

        badgeTxt = new TextView(this);
        badgeTxt.setText("IA VOICE • 2027");
        badgeTxt.setTextColor(Color.parseColor("#E0AAFF"));
        badgeTxt.setTextSize(11);
        badgeTxt.setTypeface(Typeface.DEFAULT_BOLD);
        badgeTxt.setPadding(24, 10, 24, 10);
        badgeTxt.setBackground(pill(Color.parseColor("#1B1438"), Color.parseColor("#2D1B54"), Color.parseColor("#7B2CBF"), 50));
        header.addView(badgeTxt);
        root.addView(header);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, 28, 0, 24);
        row.setLayoutParams(rlp);

        micBtn = new Button(this);
        micBtn.setText("INICIANDO...");
        micBtn.setTextColor(Color.WHITE);
        micBtn.setTextSize(14);
        micBtn.setTypeface(Typeface.DEFAULT_BOLD);
        micBtn.setBackground(pill(Color.parseColor("#D90429"), Color.parseColor("#9B001C"), Color.parseColor("#FF4D6D"), 40));
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, 128, 2.3f);
        b1.setMargins(0, 0, 16, 0);
        micBtn.setLayoutParams(b1);
        micBtn.setOnClickListener(v -> startListen());
        row.addView(micBtn);

        clearBtn = new Button(this);
        clearBtn.setText("LIMPIAR");
        clearBtn.setTextColor(Color.parseColor("#CBD5E1"));
        clearBtn.setTextSize(13);
        clearBtn.setTypeface(Typeface.DEFAULT_BOLD);
        clearBtn.setBackground(pill(Color.parseColor("#1E293B"), Color.parseColor("#0F172A"), Color.parseColor("#475569"), 40));
        clearBtn.setLayoutParams(new LinearLayout.LayoutParams(0, 128, 1f));
        clearBtn.setOnClickListener(v -> { clearAll(); speak("Listo, limpie tus pendientes."); });
        row.addView(clearBtn);
        root.addView(row);

        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(32, 24, 32, 24);
        statusCard.setBackground(pill(Color.parseColor("#0F172A"), Color.parseColor("#131C31"), Color.parseColor("#1E293B"), 32));
        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(-1, -2);
        sclp.setMargins(0, 0, 0, 24);
        statusCard.setLayoutParams(sclp);

        statusTxt = new TextView(this);
        statusTxt.setTextColor(Color.parseColor("#00F5D4"));
        statusTxt.setTextSize(15);
        statusTxt.setTypeface(Typeface.DEFAULT_BOLD);
        statusCard.addView(statusTxt);

        replyTxt = new TextView(this);
        replyTxt.setTextColor(Color.parseColor("#E2E8F0"));
        replyTxt.setTextSize(14);
        replyTxt.setPadding(0, 8, 0, 0);
        statusCard.addView(replyTxt);
        root.addView(statusCard);

        ScrollView scroll = new ScrollView(this);
        cardsBox = new LinearLayout(this);
        cardsBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(cardsBox);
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
                if (name.isEmpty()) speak("Hola, soy Aura Bitacora. Como te llamas?");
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

    private void setBtn(String txt, int c1, int c2, int st) {
        handler.post(() -> { micBtn.setText(txt); micBtn.setBackground(pill(c1, c2, st, 40)); });
    }

    private void startListen() {
        if (isSpeaking) return;
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) am.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0);
            recognizer.cancel();
            isListening = true;
            setBtn("ESCUCHANDO...", Color.parseColor("#D90429"), Color.parseColor("#8D0801"), Color.parseColor("#FF758F"));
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
            setBtn("HABLANDO...", Color.parseColor("#3A0CA3"), Color.parseColor("#4361EE"), Color.parseColor("#4CC9F0"));
            replyTxt.setText(text);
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
            String cn = heard.replaceAll("(?i)(me llamo|soy|mi nombre es|hola|aura|bitacora)", "").trim();
            if (cn.length() < 2) cn = "Erick";
            cn = cn.substring(0, 1).toUpperCase() + cn.substring(1);
            if (cn.equalsIgnoreCase("eric")) cn = "Erick";
            prefs.edit().putString("user_name", cn).apply();
            speak("Mucho gusto, " + cn + ". Di Aura o Bitacora cuando me necesites.");
            return;
        }
        String low = heard.toLowerCase();
        boolean hasCmd = low.contains("aura") || low.contains("bitacora") || low.contains("bitácora") || low.contains("recuerd") || low.contains("recuérd") || low.contains("avis") || low.contains("avís") || low.contains("alarma") || low.startsWith("en "); if (!orderMode && !hasCmd) {
            handler.postDelayed(this::startListen, 150);
            return;
        }
        String cmd = heard.replaceAll("(?i)(aura|bit[aá]cora)[,.:;\\s]*", "").trim();
        if (cmd.isEmpty()) {
            orderMode = true;
            speak("Dime, " + name + ".");
            return;
        }
        orderMode = false;
        setBtn("PROCESANDO...", Color.parseColor("#1E293B"), Color.parseColor("#334155"), Color.parseColor("#00F5D4"));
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
                String prompt = "Asistente personal Aura para " + name + ". Hora actual: " + nowInfo + ". Usuario dijo: " + heard + ". Pendientes: " + list.toString() +
                    " Si el texto es ruido ininteligible o sin orden clara, usa accion responder y respuesta vacia. Responde SOLO JSON con claves accion (agregar, borrar_todo, borrar_uno, responder), tareas (lista de objetos con texto, aviso hora HH:mm, segundos int obligatorio si hay tiempo relativo ej 20 para 20 segundos), id_borrar (int), respuesta (string).";

                String base = new String(Base64.decode(URL_B64, Base64.DEFAULT), "UTF-8");
                HttpURLConnection c = (HttpURLConnection) new URL(base + API_KEY.trim()).openConnection();
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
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
                    String msg = "Error API (" + code + "): actualiza GEMINI_KEY con tu clave AIzaSy.";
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
            try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(tr, pi), pi); } catch (Throwable t) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, tr, pi); }
        }
    }

    private void cancelAlarm(int id) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(this, id, new Intent(this, AlarmReceiver.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (am != null) am.cancel(pi);
    }

    private void refreshList() {
        String name = prefs.getString("user_name", "");
        statusTxt.setText(name.isEmpty() ? "CALIBRANDO VOZ..." : "ASISTENTE DE " + name.toUpperCase());
        replyTxt.setText(prefs.getString("last_reply", "Di Aura o Bitacora para comenzar."));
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
            cardsBox.removeAllViews();
            if (active.length() == 0) {
                TextView empty = new TextView(this);
                empty.setText("Sin pendientes activos.");
                empty.setTextColor(Color.parseColor("#64748B"));
                empty.setTextSize(15);
                cardsBox.addView(empty);
                return;
            }
            for (int i = 0; i < active.length(); i++) {
                JSONObject t = active.getJSONObject(i);
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(32, 24, 32, 24);
                card.setBackground(pill(Color.parseColor("#111827"), Color.parseColor("#1E1B4B"), Color.parseColor("#6366F1"), 28));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
                clp.setMargins(0, 0, 0, 18);
                card.setLayoutParams(clp);
                TextView tv = new TextView(this);
                tv.setText(t.getString("text"));
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(16);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
                card.addView(tv);
                long due = t.optLong("due_ms", 0);
                if (due > 0) {
                    long rem = (due - now) / 1000;
                    long d = rem / 86400, h = (rem % 86400) / 3600, m = (rem % 3600) / 60, s = rem % 60;
                    String clock = d > 0 ? String.format("%dd %02dh %02dm %02ds", d, h, m, s)
                        : (h > 0 ? String.format("%02dh %02dm %02ds", h, m, s) : String.format("%02dm %02ds", m, s));
                    TextView tm = new TextView(this);
                    tm.setText("TIEMPO RESTANTE: " + clock);
                    tm.setTextColor(Color.parseColor("#00F5D4"));
                    tm.setTextSize(12);
                    tm.setPadding(0, 10, 0, 0);
                    card.addView(tm);
                }
                cardsBox.addView(card);
            }
        } catch (Exception ignored) {}
    }

    @Override public void onReadyForSpeech(Bundle p) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float r) {}
    @Override public void onBufferReceived(byte[] b) {}
    @Override public void onEndOfSpeech() { isListening = false; }
    @Override public void onError(int e) { isListening = false; if (!isSpeaking && !isPaused) handler.postDelayed(this::startListen, 300); }
    @Override public void onPartialResults(Bundle p) {}
    @Override public void onEvent(int t, Bundle p) {}
    @Override protected void onNewIntent(Intent ni) { super.onNewIntent(ni); setIntent(ni); String am = ni != null ? ni.getStringExtra("ALARM_MSG") : null; if (am != null && !am.isEmpty()) { ni.removeExtra("ALARM_MSG"); speak("Atención, " + am); } }
    @Override protected void onResume() { super.onResume(); isPaused = false; handler.post(ticker); if (!isSpeaking && !isListening) handler.postDelayed(this::startListen, 300); }
    @Override protected void onPause() { super.onPause(); isPaused = true; isListening = false; orderMode = false; handler.removeCallbacks(ticker); try { if (recognizer != null) recognizer.cancel(); } catch (Exception ignored) {} }
    @Override protected void onDestroy() { if (recognizer != null) recognizer.destroy(); if (tts != null) tts.shutdown(); super.onDestroy(); }
}
