package com.aura.voice2027;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.os.*;
import android.speech.*;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity implements RecognitionListener {
    private static final String API_KEY = "__SECRET_KEY__";
    private static final String URL_B64 = "aHR0cHM6Ly9nZW5lcmF0aXZlbGFuZ3VhZ2UuZ29vZ2xlYXBpcy5jb20vdjFiZXRhL21vZGVscy9nZW1pbmktMy41LWZsYXNoLWxpdGU6Z2VuZXJhdGVDb250ZW50P2tleT0=";
    private TextView statusTxt, replyTxt;
    private Button micBtn, clearBtn;
    private LinearLayout cardsBox;
    private SharedPreferences prefs;
    private SpeechRecognizer recognizer;
    private Intent speechIntent;
    private TextToSpeech tts;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isListening = false, isSpeaking = false, isPaused = false;
    private Runnable ticker = new Runnable() { @Override public void run() { refreshList(); handler.postDelayed(this, 1000); } };

    private GradientDrawable pill(int c1, int c2, int stroke, int rad) {
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{c1, c2});
        gd.setCornerRadius(rad);
        if (stroke != 0) gd.setStroke(3, stroke);
        return gd;
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        prefs = getSharedPreferences("bitacora_prefs", MODE_PRIVATE);
        if (prefs.getString("user_name", "").equalsIgnoreCase("eric") || prefs.getString("user_name", "").isEmpty())
            prefs.edit().remove("user_name").apply();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#060913"));
        root.setPadding(40, 44, 40, 32);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("AURA • IA VOICE 2027");
        title.setTextColor(Color.parseColor("#00F5D4"));
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(title);
        clearBtn = new Button(this);
        clearBtn.setText("LIMPIAR");
        clearBtn.setTextColor(Color.WHITE);
        clearBtn.setTextSize(12);
        clearBtn.setBackground(pill(Color.parseColor("#1E293B"), Color.parseColor("#334155"), Color.parseColor("#475569"), 24));
        clearBtn.setOnClickListener(v -> { prefs.edit().putString("tasks", "[]").apply(); refreshList(); speak("Listo Erick, todo limpio."); });
        top.addView(clearBtn);
        root.addView(top);
        micBtn = new Button(this);
        micBtn.setText("ACTIVAR ESCUCHA");
        micBtn.setTextColor(Color.WHITE);
        micBtn.setTextSize(16);
        micBtn.setTypeface(Typeface.DEFAULT_BOLD);
        micBtn.setBackground(pill(Color.parseColor("#00B4D8"), Color.parseColor("#7B2CBF"), 0, 32));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, 140);
        mlp.setMargins(0, 28, 0, 24);
        micBtn.setLayoutParams(mlp);
        micBtn.setOnClickListener(v -> startListen());
        root.addView(micBtn);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(28, 22, 28, 22);
        card.setBackground(pill(Color.parseColor("#0F172A"), Color.parseColor("#1E1B4B"), Color.parseColor("#00F5D4"), 28));
        statusTxt = new TextView(this);
        statusTxt.setTextColor(Color.parseColor("#00F5D4"));
        statusTxt.setTextSize(14);
        statusTxt.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(statusTxt);
        replyTxt = new TextView(this);
        replyTxt.setTextColor(Color.parseColor("#F8FAFC"));
        replyTxt.setTextSize(15);
        replyTxt.setPadding(0, 8, 0, 0);
        card.addView(replyTxt);
        root.addView(card);
        ScrollView sv = new ScrollView(this);
        cardsBox = new LinearLayout(this);
        cardsBox.setOrientation(LinearLayout.VERTICAL);
        cardsBox.setPadding(0, 24, 0, 0);
        sv.addView(cardsBox);
        root.addView(sv);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                    @Override public void onStart(String id) { isSpeaking = true; runOnUiThread(() -> statusTxt.setText("HABLANDO...")); }
                    @Override public void onDone(String id) { isSpeaking = false; if (!isPaused) handler.postDelayed(() -> startListen(), 250); }
                    @Override public void onError(String id) { isSpeaking = false; if (!isPaused) handler.postDelayed(() -> startListen(), 250); }
                });
                String am = getIntent() != null ? getIntent().getStringExtra("ALARM_MSG") : null;
                if (am != null && !am.isEmpty()) { getIntent().removeExtra("ALARM_MSG"); triggerAlert(am); }
                else String un = prefs.getString("user_name", ""); if (un.isEmpty()) { speak("Hola, ¿cómo te llamas?"); } else { speak("Listo " + un + ", te escucho."); }
            }
        });
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(this);
        speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
        speechIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L);
        speechIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L);
        refreshList();
    }
    private void triggerAlert(String msg) {
        try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(VibrationEffect.createOneShot(1200, VibrationEffect.DEFAULT_AMPLITUDE)); } catch (Throwable ignored) {}
        replyTxt.setText("⏰ RECORDATORIO: " + msg);
        speak("Atención Erick, " + msg);
    }
    private void speak(String t) {
        runOnUiThread(() -> replyTxt.setText(t));
        if (tts != null) {
            Bundle b = new Bundle(); b.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "u");
            b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM);
            tts.speak(t, TextToSpeech.QUEUE_FLUSH, b, "u");
        }
    }
    private void startListen() {
        if (isSpeaking || isPaused || isListening) return;
        isListening = true;
        runOnUiThread(() -> { statusTxt.setText("ESCUCHANDO..."); micBtn.setText("ESCUCHANDO TU VOZ..."); micBtn.setBackground(pill(Color.parseColor("#EF4444"), Color.parseColor("#B91C1C"), 0, 32)); });
        try { recognizer.startListening(speechIntent); } catch (Throwable e) { isListening = false; }
    }
    @Override public void onResults(Bundle r) {
        isListening = false;
        ArrayList<String> m = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        String heard = (m != null && !m.isEmpty()) ? m.get(0).trim() : "";
        if (heard.length() < 3) { if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 200); return; }
        String un2 = prefs.getString("user_name", ""); if (un2.isEmpty()) { String nm = heard.replaceAll("(?i).*(me llamo|soy|mi nombre es)\s+", "").trim(); if (nm.equalsIgnoreCase("eric")) nm = "Erick"; prefs.edit().putString("user_name", nm).apply(); speak("Mucho gusto " + nm + ", ¿en qué te ayudo?"); return; } statusTxt.setText("PROCESANDO: " + heard);
        askGemini(heard);
    }
    private void askGemini(String heard) {
        new Thread(() -> {
            try {
                String now = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
                String prompt = "Asistente AURA para Erick. Hora actual: " + now + ". Usuario dijo: " + heard + ". Responde SOLO JSON: {\"accion\":\"agregar|borrar_todo|responder\",\"texto\":\"tarea corta\",\"segundos\":20,\"respuesta\":\"confirmacion corta a Erick\"}. Si dice 'en X segundos/minutos', calcula segundos exactos (ej 20).";
                HttpURLConnection c = (HttpURLConnection) new URL(new String(Base64.decode(URL_B64, 0), "UTF-8") + API_KEY.trim()).openConnection();
                c.setRequestMethod("POST"); c.setRequestProperty("Content-Type", "application/json"); c.setDoOutput(true);
                String body = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", prompt))))).toString();
                try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getResponseCode() < 300 ? c.getInputStream() : c.getErrorStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder(); String l; while ((l = br.readLine()) != null) sb.append(l); br.close();
                String raw = new JSONObject(sb.toString()).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
                JSONObject res = new JSONObject(raw.substring(raw.indexOf("{"), raw.lastIndexOf("}") + 1));
                String acc = res.optString("accion", "responder");
                if ("borrar_todo".equals(acc)) prefs.edit().putString("tasks", "[]").apply();
                else if ("agregar".equals(acc)) {
                    int seg = Math.max(5, res.optInt("segundos", 20));
                    long tr = System.currentTimeMillis() + seg * 1000L;
                    JSONArray arr = new JSONArray(prefs.getString("tasks", "[]"));
                    arr.put(new JSONObject().put("id", System.currentTimeMillis()).put("text", res.optString("texto", heard)).put("tr", tr));
                    prefs.edit().putString("tasks", arr.toString()).apply();
                    PendingIntent pi = PendingIntent.getBroadcast(this, (int)(tr % 100000), new Intent(this, AlarmReceiver.class).putExtra("MSG", res.optString("texto", heard)), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
                    try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(tr, pi), pi); } catch (Throwable t) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, tr, pi); }
                }
                runOnUiThread(this::refreshList);
                speak(res.optString("respuesta", "Listo Erick."));
            } catch (Throwable e) { speak("No pude conectar, intenta de nuevo."); }
        }).start();
    }
    private void refreshList() {
        cardsBox.removeAllViews();
        try {
            JSONArray arr = new JSONArray(prefs.getString("tasks", "[]")), keep = new JSONArray();
            long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i); long rem = (t.getLong("tr") - now) / 1000;
                if (rem <= 0) { triggerAlert(t.getString("text")); continue; }
                keep.put(t);
                TextView tv = new TextView(this);
                tv.setText(String.format(Locale.getDefault(), "⏳ %02d:%02d  •  %s", rem / 60, rem % 60, t.getString("text")));
                tv.setTextColor(Color.WHITE); tv.setTextSize(16); tv.setPadding(28, 24, 28, 24);
                tv.setBackground(pill(Color.parseColor("#1E1B4B"), Color.parseColor("#0F172A"), Color.parseColor("#7B2CBF"), 22));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 16); tv.setLayoutParams(lp);
                cardsBox.addView(tv);
            }
            prefs.edit().putString("tasks", keep.toString()).apply();
        } catch (Throwable ignored) {}
    }
    @Override protected void onNewIntent(Intent ni) { super.onNewIntent(ni); String am = ni != null ? ni.getStringExtra("ALARM_MSG") : null; if (am != null && !am.isEmpty()) triggerAlert(am); }
    @Override protected void onResume() { super.onResume(); isPaused = false; handler.post(ticker); if (!isSpeaking && !isListening) handler.postDelayed(this::startListen, 300); }
    @Override protected void onPause() { super.onPause(); isPaused = true; isListening = false; handler.removeCallbacks(ticker); try { recognizer.cancel(); } catch (Throwable ignored) {} }
    @Override public void onError(int e) { isListening = false; if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 300); }
    @Override public void onReadyForSpeech(Bundle p) {} @Override public void onBeginningOfSpeech() {} @Override public void onRmsChanged(float r) {} @Override public void onBufferReceived(byte[] b) {} @Override public void onEndOfSpeech() {} @Override public void onPartialResults(Bundle p) {} @Override public void onEvent(int t, Bundle p) {}
}
