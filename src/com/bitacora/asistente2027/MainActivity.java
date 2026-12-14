package com.bitacora.asistente2027;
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
import java.util.*;

public class MainActivity extends Activity implements RecognitionListener {
    private static final String API_KEY = "__SECRET_KEY__";
    private static final String URL_B64 = "aHR0cHM6Ly9nZW5lcmF0aXZlbGFuZ3VhZ2UuZ29vZ2xlYXBpcy5jb20vdjFiZXRhL21vZGVscy9nZW1pbmktMy41LWZsYXNoLWxpdGU6Z2VuZXJhdGVDb250ZW50P2tleT0=";
    private TextView statusTxt, replyTxt, userBadge;
    private Button micBtn, clearBtn;
    private LinearLayout cardsBox;
    private SharedPreferences prefs;
    private SpeechRecognizer recognizer;
    private Intent speechIntent;
    private TextToSpeech tts;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isListening = false, isSpeaking = false, isPaused = false;
    private Runnable ticker = new Runnable() { @Override public void run() { refreshList(); handler.postDelayed(this, 1000); } };
    private GradientDrawable chromeSlice(int c1, int c2, int c3, int stroke, int rad) {
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2, c3});
        gd.setCornerRadius(rad); if (stroke != 0) gd.setStroke(3, stroke); return gd;
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("bitacora_chrome_v8", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.parseColor("#090A0F")); root.setPadding(34, 40, 34, 26);
        LinearLayout s1 = new LinearLayout(this); s1.setGravity(Gravity.CENTER_VERTICAL); s1.setPadding(24, 20, 24, 20);
        s1.setBackground(chromeSlice(Color.parseColor("#181B24"), Color.parseColor("#2E3442"), Color.parseColor("#14171F"), Color.parseColor("#CBD5E1"), 24));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(-1, -2); lp1.setMargins(0, 0, 20, 0); s1.setLayoutParams(lp1);
        TextView title = new TextView(this); title.setText("ASISTENTE BITÁCORA"); title.setTextColor(Color.parseColor("#F1F5F9")); title.setTextSize(18); title.setTypeface(Typeface.DEFAULT_BOLD); title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); s1.addView(title);
        clearBtn = new Button(this); clearBtn.setText("LIMPIAR"); clearBtn.setTextColor(Color.WHITE); clearBtn.setTextSize(11);
        clearBtn.setBackground(chromeSlice(Color.parseColor("#B83B66"), Color.parseColor("#E27396"), Color.parseColor("#881337"), 0, 18));
        clearBtn.setOnClickListener(v -> { prefs.edit().putString("tasks", "[]").apply(); refreshList(); speak("Todo limpio."); }); s1.addView(clearBtn); root.addView(s1);
        userBadge = new TextView(this); userBadge.setTextColor(Color.parseColor("#E27396")); userBadge.setTextSize(13); userBadge.setPadding(16, 12, 12, 10); userBadge.setOnClickListener(v -> { prefs.edit().remove("user_name").apply(); speak("Dime tu nombre."); }); root.addView(userBadge);
        micBtn = new Button(this); micBtn.setText("DI \"BITÁCORA\" O TOCA AQUÍ"); micBtn.setTextColor(Color.parseColor("#090A0F")); micBtn.setTextSize(15); micBtn.setTypeface(Typeface.DEFAULT_BOLD);
        micBtn.setBackground(chromeSlice(Color.parseColor("#94A3B8"), Color.parseColor("#F8FAFC"), Color.parseColor("#64748B"), Color.parseColor("#C86D7E"), 26));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, 136); mlp.setMargins(22, 6, 0, 24); micBtn.setLayoutParams(mlp); micBtn.setOnClickListener(v -> startListen()); root.addView(micBtn);
        LinearLayout s2 = new LinearLayout(this); s2.setOrientation(LinearLayout.VERTICAL); s2.setPadding(26, 22, 26, 22);
        s2.setBackground(chromeSlice(Color.parseColor("#16111B"), Color.parseColor("#262B36"), Color.parseColor("#12141C"), Color.parseColor("#C86D7E"), 24));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2); lp2.setMargins(0, 0, 18, 0); s2.setLayoutParams(lp2);
        statusTxt = new TextView(this); statusTxt.setTextColor(Color.parseColor("#E2E8F0")); statusTxt.setTextSize(14); statusTxt.setTypeface(Typeface.DEFAULT_BOLD); s2.addView(statusTxt);
        replyTxt = new TextView(this); replyTxt.setTextColor(Color.WHITE); replyTxt.setTextSize(15); replyTxt.setPadding(0, 8, 0, 0); s2.addView(replyTxt); root.addView(s2);
        ScrollView sv = new ScrollView(this); cardsBox = new LinearLayout(this); cardsBox.setOrientation(LinearLayout.VERTICAL); cardsBox.setPadding(16, 24, 0, 0); sv.addView(cardsBox); root.addView(sv);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        initVoice(); refreshList();
    }
    private void initVoice() {
        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                    @Override public void onStart(String id) { isSpeaking = true; runOnUiThread(() -> statusTxt.setText("HABLANDO...")); }
                    @Override public void onDone(String id) { isSpeaking = false; if (!isPaused) handler.postDelayed(() -> startListen(), 250); }
                    @Override public void onError(String id) { isSpeaking = false; if (!isPaused) handler.postDelayed(() -> startListen(), 250); }
                });
                String am = getIntent() != null ? getIntent().getStringExtra("ALARM_MSG") : null;
                String un = prefs.getString("user_name", "");
                userBadge.setText(un.isEmpty() ? "Perfil: Sin nombre (toca para cambiar)" : "Perfil: " + un + " (toca para cambiar)");
                if (am != null && !am.isEmpty()) { getIntent().removeExtra("ALARM_MSG"); triggerAlert(am); }
                else if (un.isEmpty()) speak("Hola, ¿cómo te llamas?");
                else speak("Listo " + un + ", te escucho.");
            }
        });
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this); recognizer.setRecognitionListener(this);
            speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH); speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
            speechIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L);
        } catch (Throwable ignored) {}
    }
    private void triggerAlert(String msg) { try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(VibrationEffect.createOneShot(1200, VibrationEffect.DEFAULT_AMPLITUDE)); } catch (Throwable ignored) {} speak("Atención " + prefs.getString("user_name", "Erick") + ", " + msg); }
    private void speak(String t) { runOnUiThread(() -> replyTxt.setText(t)); if (tts != null) { Bundle b = new Bundle(); b.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "u"); b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM); tts.speak(t, TextToSpeech.QUEUE_FLUSH, b, "u"); } }
    private void startListen() { if (isSpeaking || isPaused || isListening || recognizer == null) return; isListening = true; runOnUiThread(() -> { statusTxt.setText("ESCUCHANDO..."); micBtn.setText("ESCUCHANDO TU VOZ..."); }); try { recognizer.startListening(speechIntent); } catch (Throwable e) { isListening = false; } }
    @Override public void onResults(Bundle r) {
        isListening = false; ArrayList<String> m = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        String heard = (m != null && !m.isEmpty()) ? m.get(0).trim() : ""; if (heard.length() < 2) { if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 200); return; }
        String un = prefs.getString("user_name", "");
        if (un.isEmpty()) { String nm = heard.replaceAll("(?i).*(me llamo|soy|mi nombre es)\\s+", "").trim(); if (nm.matches("(?i)(eric|aric|erik|heric|erick).*")) nm = "Erick"; prefs.edit().putString("user_name", nm).apply(); userBadge.setText("Perfil: " + nm + " (toca para cambiar)"); speak("Mucho gusto " + nm + ", ¿en qué te ayudo?"); return; }
        statusTxt.setText("PROCESANDO: " + heard); askGemini(heard, un);
    }
    private void askGemini(String heard, String un) {
        new Thread(() -> {
            try {
                String prompt = "Asistente Bitácora para " + un + ". Usuario dijo: " + heard + ". Responde SOLO JSON: {\"accion\":\"agregar|borrar_todo|responder\",\"texto\":\"tarea corta\",\"segundos\":20,\"respuesta\":\"confirmacion corta a " + un + "\"}. Si dice 'en X segundos/minutos', calcula segundos exactos.";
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
                    int seg = Math.max(5, res.optInt("segundos", 20)); long tr = System.currentTimeMillis() + seg * 1000L;
                    JSONArray arr = new JSONArray(prefs.getString("tasks", "[]")); arr.put(new JSONObject().put("text", res.optString("texto", heard)).put("tr", tr)); prefs.edit().putString("tasks", arr.toString()).apply();
                    PendingIntent pi = PendingIntent.getBroadcast(this, (int)(tr % 100000), new Intent(this, AlarmReceiver.class).putExtra("MSG", res.optString("texto", heard)), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE); try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(tr, pi), pi); } catch (Throwable t) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, tr, pi); }
                }
                runOnUiThread(this::refreshList); speak(res.optString("respuesta", "Listo " + un + "."));
            } catch (Throwable e) { speak("Intenta de nuevo, " + un + "."); }
        }).start();
    }
    private void refreshList() {
        cardsBox.removeAllViews();
        try {
            JSONArray arr = new JSONArray(prefs.getString("tasks", "[]")), keep = new JSONArray(); long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i); long rem = (t.getLong("tr") - now) / 1000;
                if (rem <= 0) { triggerAlert(t.getString("text")); continue; }
                keep.put(t); TextView tv = new TextView(this); tv.setText(String.format(Locale.getDefault(), "⏳ %02d:%02d  •  %s", rem / 60, rem % 60, t.getString("text")));
                tv.setTextColor(Color.WHITE); tv.setTextSize(16); tv.setPadding(28, 24, 28, 24);
                tv.setBackground(chromeSlice(Color.parseColor("#181B24"), Color.parseColor("#2E3442"), Color.parseColor("#14171F"), Color.parseColor("#C86D7E"), 22));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 18); tv.setLayoutParams(lp); cardsBox.addView(tv);
            }
            prefs.edit().putString("tasks", keep.toString()).apply();
        } catch (Throwable ignored) {}
    }
    @Override protected void onNewIntent(Intent ni) { super.onNewIntent(ni); String am = ni != null ? ni.getStringExtra("ALARM_MSG") : null; if (am != null && !am.isEmpty()) triggerAlert(am); }
    @Override protected void onResume() { super.onResume(); isPaused = false; handler.post(ticker); if (!isSpeaking && !isListening) handler.postDelayed(this::startListen, 300); }
    @Override protected void onPause() { super.onPause(); isPaused = true; isListening = false; handler.removeCallbacks(ticker); try { if (recognizer != null) recognizer.cancel(); } catch (Throwable ignored) {} }
    @Override public void onError(int e) { isListening = false; if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 300); }
    @Override public void onReadyForSpeech(Bundle p) {} @Override public void onBeginningOfSpeech() {} @Override public void onRmsChanged(float r) {} @Override public void onBufferReceived(byte[] b) {} @Override public void onEndOfSpeech() {} @Override public void onPartialResults(Bundle p) {} @Override public void onEvent(int t, Bundle p) {}
}
    private void triggerAlert(String msg) { try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(VibrationEffect.createOneShot(1200, VibrationEffect.DEFAULT_AMPLITUDE)); } catch (Throwable ignored) {} speak("Atención " + prefs.getString("user_name", "Erick") + ", " + msg); }
    private void speak(String t) { runOnUiThread(() -> replyTxt.setText(t)); if (tts != null) { Bundle b = new Bundle(); b.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "u"); b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM); tts.speak(t, TextToSpeech.QUEUE_FLUSH, b, "u"); } }
    private void startListen() { if (isSpeaking || isPaused || isListening || recognizer == null) return; isListening = true; runOnUiThread(() -> { statusTxt.setText("ESCUCHANDO..."); micBtn.setText("ESCUCHANDO TU VOZ..."); }); try { recognizer.startListening(speechIntent); } catch (Throwable e) { isListening = false; } }
    @Override public void onResults(Bundle r) {
        isListening = false; ArrayList<String> m = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        String heard = (m != null && !m.isEmpty()) ? m.get(0).trim() : ""; if (heard.length() < 2) { if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 200); return; }
        String un = prefs.getString("user_name", "");
        if (un.isEmpty()) { String nm = heard.replaceAll("(?i).*(me llamo|soy|mi nombre es)\\s+", "").trim(); if (nm.matches("(?i)(eric|aric|erik|heric|erick).*")) nm = "Erick"; prefs.edit().putString("user_name", nm).apply(); userBadge.setText("Perfil: " + nm + " (toca para cambiar)"); speak("Mucho gusto " + nm + ", ¿en qué te ayudo?"); return; }
        statusTxt.setText("PROCESANDO: " + heard); askGemini(heard, un);
    }
    private void askGemini(String heard, String un) {
        new Thread(() -> {
            try {
                String prompt = "Asistente Bitácora para " + un + ". Usuario dijo: " + heard + ". Responde SOLO JSON: {\"accion\":\"agregar|borrar_todo|responder\",\"texto\":\"tarea corta\",\"segundos\":20,\"respuesta\":\"confirmacion corta a " + un + "\"}. Si dice 'en X segundos/minutos', calcula segundos exactos.";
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
                    int seg = Math.max(5, res.optInt("segundos", 20)); long tr = System.currentTimeMillis() + seg * 1000L;
                    JSONArray arr = new JSONArray(prefs.getString("tasks", "[]")); arr.put(new JSONObject().put("text", res.optString("texto", heard)).put("tr", tr)); prefs.edit().putString("tasks", arr.toString()).apply();
                    PendingIntent pi = PendingIntent.getBroadcast(this, (int)(tr % 100000), new Intent(this, AlarmReceiver.class).putExtra("MSG", res.optString("texto", heard)), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE); try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(tr, pi), pi); } catch (Throwable t) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, tr, pi); }
                }
                runOnUiThread(this::refreshList); speak(res.optString("respuesta", "Listo " + un + "."));
            } catch (Throwable e) { speak("Intenta de nuevo, " + un + "."); }
        }).start();
    }
    private void refreshList() {
        cardsBox.removeAllViews();
        try {
            JSONArray arr = new JSONArray(prefs.getString("tasks", "[]")), keep = new JSONArray(); long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i); long rem = (t.getLong("tr") - now) / 1000;
                if (rem <= 0) { triggerAlert(t.getString("text")); continue; }
                keep.put(t); TextView tv = new TextView(this); tv.setText(String.format(Locale.getDefault(), "⏳ %02d:%02d  •  %s", rem / 60, rem % 60, t.getString("text")));
                tv.setTextColor(Color.WHITE); tv.setTextSize(16); tv.setPadding(28, 24, 28, 24);
                tv.setBackground(chromeSlice(Color.parseColor("#181B24"), Color.parseColor("#2E3442"), Color.parseColor("#14171F"), Color.parseColor("#C86D7E"), 22));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 18); tv.setLayoutParams(lp); cardsBox.addView(tv);
            }
            prefs.edit().putString("tasks", keep.toString()).apply();
        } catch (Throwable ignored) {}
    }
    @Override protected void onNewIntent(Intent ni) { super.onNewIntent(ni); String am = ni != null ? ni.getStringExtra("ALARM_MSG") : null; if (am != null && !am.isEmpty()) triggerAlert(am); }
    @Override protected void onResume() { super.onResume(); isPaused = false; handler.post(ticker); if (!isSpeaking && !isListening) handler.postDelayed(this::startListen, 300); }
    @Override protected void onPause() { super.onPause(); isPaused = true; isListening = false; handler.removeCallbacks(ticker); try { if (recognizer != null) recognizer.cancel(); } catch (Throwable ignored) {} }
    @Override public void onError(int e) { isListening = false; if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 300); }
    @Override public void onReadyForSpeech(Bundle p) {} @Override public void onBeginningOfSpeech() {} @Override public void onRmsChanged(float r) {} @Override public void onBufferReceived(byte[] b) {} @Override public void onEndOfSpeech() {} @Override public void onPartialResults(Bundle p) {} @Override public void onEvent(int t, Bundle p) {}
}
    private void triggerAlert(String msg) { try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(VibrationEffect.createOneShot(1200, VibrationEffect.DEFAULT_AMPLITUDE)); } catch (Throwable ignored) {} speak("Atención " + prefs.getString("user_name", "Erick") + ", " + msg); }
    private void speak(String t) { runOnUiThread(() -> replyTxt.setText(t)); if (tts != null) { Bundle b = new Bundle(); b.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "u"); b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM); tts.speak(t, TextToSpeech.QUEUE_FLUSH, b, "u"); } }
    private void startListen() { if (isSpeaking || isPaused || isListening || recognizer == null) return; isListening = true; runOnUiThread(() -> { statusTxt.setText("ESCUCHANDO..."); micBtn.setText("ESCUCHANDO TU VOZ..."); }); try { recognizer.startListening(speechIntent); } catch (Throwable e) { isListening = false; } }
    @Override public void onResults(Bundle r) {
        isListening = false; ArrayList<String> m = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        String heard = (m != null && !m.isEmpty()) ? m.get(0).trim() : ""; if (heard.length() < 2) { if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 200); return; }
        String un = prefs.getString("user_name", "");
        if (un.isEmpty()) { String nm = heard.replaceAll("(?i).*(me llamo|soy|mi nombre es)\\s+", "").trim(); if (nm.matches("(?i)(eric|aric|erik|heric|erick).*")) nm = "Erick"; prefs.edit().putString("user_name", nm).apply(); userBadge.setText("Perfil: " + nm + " (toca para cambiar)"); speak("Mucho gusto " + nm + ", ¿en qué te ayudo?"); return; }
        statusTxt.setText("PROCESANDO: " + heard); askGemini(heard, un);
    }
    private void askGemini(String heard, String un) {
        new Thread(() -> {
            try {
                String prompt = "Asistente Bitácora para " + un + ". Usuario dijo: " + heard + ". Responde SOLO JSON: {\"accion\":\"agregar|borrar_todo|responder\",\"texto\":\"tarea corta\",\"segundos\":20,\"respuesta\":\"confirmacion corta a " + un + "\"}. Si dice 'en X segundos/minutos', calcula segundos exactos.";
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
                    int seg = Math.max(5, res.optInt("segundos", 20)); long tr = System.currentTimeMillis() + seg * 1000L;
                    JSONArray arr = new JSONArray(prefs.getString("tasks", "[]")); arr.put(new JSONObject().put("text", res.optString("texto", heard)).put("tr", tr)); prefs.edit().putString("tasks", arr.toString()).apply();
                    PendingIntent pi = PendingIntent.getBroadcast(this, (int)(tr % 100000), new Intent(this, AlarmReceiver.class).putExtra("MSG", res.optString("texto", heard)), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE); try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(tr, pi), pi); } catch (Throwable t) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, tr, pi); }
                }
                runOnUiThread(this::refreshList); speak(res.optString("respuesta", "Listo " + un + "."));
            } catch (Throwable e) { speak("Intenta de nuevo, " + un + "."); }
        }).start();
    }
    private void refreshList() {
        cardsBox.removeAllViews();
        try {
            JSONArray arr = new JSONArray(prefs.getString("tasks", "[]")), keep = new JSONArray(); long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i); long rem = (t.getLong("tr") - now) / 1000;
                if (rem <= 0) { triggerAlert(t.getString("text")); continue; }
                keep.put(t); TextView tv = new TextView(this); tv.setText(String.format(Locale.getDefault(), "⏳ %02d:%02d  •  %s", rem / 60, rem % 60, t.getString("text")));
                tv.setTextColor(Color.WHITE); tv.setTextSize(16); tv.setPadding(28, 24, 28, 24);
                tv.setBackground(chromeSlice(Color.parseColor("#181B24"), Color.parseColor("#2E3442"), Color.parseColor("#14171F"), Color.parseColor("#C86D7E"), 22));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 18); tv.setLayoutParams(lp); cardsBox.addView(tv);
            }
            prefs.edit().putString("tasks", keep.toString()).apply();
        } catch (Throwable ignored) {}
    }
    @Override protected void onNewIntent(Intent ni) { super.onNewIntent(ni); String am = ni != null ? ni.getStringExtra("ALARM_MSG") : null; if (am != null && !am.isEmpty()) triggerAlert(am); }
    @Override protected void onResume() { super.onResume(); isPaused = false; handler.post(ticker); if (!isSpeaking && !isListening) handler.postDelayed(this::startListen, 300); }
    @Override protected void onPause() { super.onPause(); isPaused = true; isListening = false; handler.removeCallbacks(ticker); try { if (recognizer != null) recognizer.cancel(); } catch (Throwable ignored) {} }
    @Override public void onError(int e) { isListening = false; if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 300); }
    @Override public void onReadyForSpeech(Bundle p) {} @Override public void onBeginningOfSpeech() {} @Override public void onRmsChanged(float r) {} @Override public void onBufferReceived(byte[] b) {} @Override public void onEndOfSpeech() {} @Override public void onPartialResults(Bundle p) {} @Override public void onEvent(int t, Bundle p) {}
}
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("bitacora_chrome_v9", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.parseColor("#090A0F")); root.setPadding(34, 40, 34, 26);
        LinearLayout s1 = new LinearLayout(this); s1.setGravity(Gravity.CENTER_VERTICAL); s1.setPadding(24, 20, 24, 20);
        s1.setBackground(chromeSlice(Color.parseColor("#181B24"), Color.parseColor("#2E3442"), Color.parseColor("#14171F"), Color.parseColor("#CBD5E1"), 24));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(-1, -2); lp1.setMargins(0, 0, 20, 0); s1.setLayoutParams(lp1);
        TextView title = new TextView(this); title.setText("ASISTENTE BITÁCORA"); title.setTextColor(Color.parseColor("#F1F5F9")); title.setTextSize(18); title.setTypeface(Typeface.DEFAULT_BOLD); title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); s1.addView(title);
        clearBtn = new Button(this); clearBtn.setText("LIMPIAR"); clearBtn.setTextColor(Color.WHITE); clearBtn.setTextSize(11);
        clearBtn.setBackground(chromeSlice(Color.parseColor("#B83B66"), Color.parseColor("#E27396"), Color.parseColor("#881337"), 0, 18));
        clearBtn.setOnClickListener(v -> { prefs.edit().putString("tasks", "[]").apply(); refreshList(); speak("Todo limpio."); }); s1.addView(clearBtn); root.addView(s1);
        userBadge = new TextView(this); userBadge.setTextColor(Color.parseColor("#E27396")); userBadge.setTextSize(13); userBadge.setPadding(16, 12, 12, 10); userBadge.setOnClickListener(v -> { prefs.edit().remove("user_name").apply(); speak("Dime tu nombre."); }); root.addView(userBadge);
        micBtn = new Button(this); micBtn.setText("DI \"BITÁCORA\" O TOCA AQUÍ"); micBtn.setTextColor(Color.parseColor("#090A0F")); micBtn.setTextSize(15); micBtn.setTypeface(Typeface.DEFAULT_BOLD);
        micBtn.setBackground(chromeSlice(Color.parseColor("#94A3B8"), Color.parseColor("#F8FAFC"), Color.parseColor("#64748B"), Color.parseColor("#C86D7E"), 26));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, 136); mlp.setMargins(22, 6, 0, 24); micBtn.setLayoutParams(mlp); micBtn.setOnClickListener(v -> startListen()); root.addView(micBtn);
        LinearLayout s2 = new LinearLayout(this); s2.setOrientation(LinearLayout.VERTICAL); s2.setPadding(26, 22, 26, 22);
        s2.setBackground(chromeSlice(Color.parseColor("#16111B"), Color.parseColor("#262B36"), Color.parseColor("#12141C"), Color.parseColor("#C86D7E"), 24));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2); lp2.setMargins(0, 0, 18, 0); s2.setLayoutParams(lp2);
        statusTxt = new TextView(this); statusTxt.setTextColor(Color.parseColor("#E2E8F0")); statusTxt.setTextSize(14); statusTxt.setTypeface(Typeface.DEFAULT_BOLD); s2.addView(statusTxt);
        replyTxt = new TextView(this); replyTxt.setTextColor(Color.WHITE); replyTxt.setTextSize(15); replyTxt.setPadding(0, 8, 0, 0); s2.addView(replyTxt); root.addView(s2);
        ScrollView sv = new ScrollView(this); cardsBox = new LinearLayout(this); cardsBox.setOrientation(LinearLayout.VERTICAL); cardsBox.setPadding(16, 24, 0, 0); sv.addView(cardsBox); root.addView(sv);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        initVoice(); refreshList();
    }
    private void initVoice() {
        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                    @Override public void onStart(String id) { isSpeaking = true; runOnUiThread(() -> statusTxt.setText("HABLANDO...")); }
                    @Override public void onDone(String id) { isSpeaking = false; if (!isPaused) handler.postDelayed(() -> startListen(), 250); }
                    @Override public void onError(String id) { isSpeaking = false; if (!isPaused) handler.postDelayed(() -> startListen(), 250); }
                });
                String am = getIntent() != null ? getIntent().getStringExtra("ALARM_MSG") : null;
                String un = prefs.getString("user_name", "");
                userBadge.setText(un.isEmpty() ? "Perfil: Sin nombre (toca para cambiar)" : "Perfil: " + un + " (toca para cambiar)");
                if (am != null && !am.isEmpty()) { getIntent().removeExtra("ALARM_MSG"); triggerAlert(am); }
                else if (un.isEmpty()) speak("Hola, ¿cómo te llamas?");
                else speak("Listo " + un + ", te escucho.");
            }
        });
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this); recognizer.setRecognitionListener(this);
            speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH); speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
            speechIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L);
        } catch (Throwable ignored) {}
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("bitacora_chrome_v9", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.parseColor("#090A0F")); root.setPadding(34, 40, 34, 26);
        LinearLayout s1 = new LinearLayout(this); s1.setGravity(Gravity.CENTER_VERTICAL); s1.setPadding(24, 20, 24, 20);
        s1.setBackground(chromeSlice(Color.parseColor("#181B24"), Color.parseColor("#2E3442"), Color.parseColor("#14171F"), Color.parseColor("#CBD5E1"), 24));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(-1, -2); lp1.setMargins(0, 0, 20, 0); s1.setLayoutParams(lp1);
        TextView title = new TextView(this); title.setText("ASISTENTE BITÁCORA"); title.setTextColor(Color.parseColor("#F1F5F9")); title.setTextSize(18); title.setTypeface(Typeface.DEFAULT_BOLD); title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f)); s1.addView(title);
        clearBtn = new Button(this); clearBtn.setText("LIMPIAR"); clearBtn.setTextColor(Color.WHITE); clearBtn.setTextSize(11);
        clearBtn.setBackground(chromeSlice(Color.parseColor("#B83B66"), Color.parseColor("#E27396"), Color.parseColor("#881337"), 0, 18));
        clearBtn.setOnClickListener(v -> { prefs.edit().putString("tasks", "[]").apply(); refreshList(); speak("Todo limpio."); }); s1.addView(clearBtn); root.addView(s1);
        userBadge = new TextView(this); userBadge.setTextColor(Color.parseColor("#E27396")); userBadge.setTextSize(13); userBadge.setPadding(16, 12, 12, 10); userBadge.setOnClickListener(v -> { prefs.edit().remove("user_name").apply(); speak("Dime tu nombre."); }); root.addView(userBadge);
        micBtn = new Button(this); micBtn.setText("DI \"BITÁCORA\" O TOCA AQUÍ"); micBtn.setTextColor(Color.parseColor("#090A0F")); micBtn.setTextSize(15); micBtn.setTypeface(Typeface.DEFAULT_BOLD);
        micBtn.setBackground(chromeSlice(Color.parseColor("#94A3B8"), Color.parseColor("#F8FAFC"), Color.parseColor("#64748B"), Color.parseColor("#C86D7E"), 26));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, 136); mlp.setMargins(22, 6, 0, 24); micBtn.setLayoutParams(mlp); micBtn.setOnClickListener(v -> startListen()); root.addView(micBtn);
        LinearLayout s2 = new LinearLayout(this); s2.setOrientation(LinearLayout.VERTICAL); s2.setPadding(26, 22, 26, 22);
        s2.setBackground(chromeSlice(Color.parseColor("#16111B"), Color.parseColor("#262B36"), Color.parseColor("#12141C"), Color.parseColor("#C86D7E"), 24));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2); lp2.setMargins(0, 0, 18, 0); s2.setLayoutParams(lp2);
        statusTxt = new TextView(this); statusTxt.setTextColor(Color.parseColor("#E2E8F0")); statusTxt.setTextSize(14); statusTxt.setTypeface(Typeface.DEFAULT_BOLD); s2.addView(statusTxt);
        replyTxt = new TextView(this); replyTxt.setTextColor(Color.WHITE); replyTxt.setTextSize(15); replyTxt.setPadding(0, 8, 0, 0); s2.addView(replyTxt); root.addView(s2);
        ScrollView sv = new ScrollView(this); cardsBox = new LinearLayout(this); cardsBox.setOrientation(LinearLayout.VERTICAL); cardsBox.setPadding(16, 24, 0, 0); sv.addView(cardsBox); root.addView(sv);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        initVoice(); refreshList();
    }
    private void initVoice() {
        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("es", "MX"));
                tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                    @Override public void onStart(String id) { isSpeaking = true; runOnUiThread(() -> statusTxt.setText("HABLANDO...")); }
                    @Override public void onDone(String id) { isSpeaking = false; if (!isPaused) handler.postDelayed(() -> startListen(), 250); }
                    @Override public void onError(String id) { isSpeaking = false; if (!isPaused) handler.postDelayed(() -> startListen(), 250); }
                });
                String am = getIntent() != null ? getIntent().getStringExtra("ALARM_MSG") : null;
                String un = prefs.getString("user_name", "");
                userBadge.setText(un.isEmpty() ? "Perfil: Sin nombre (toca para cambiar)" : "Perfil: " + un + " (toca para cambiar)");
                if (am != null && !am.isEmpty()) { getIntent().removeExtra("ALARM_MSG"); triggerAlert(am); }
                else if (un.isEmpty()) speak("Hola, ¿cómo te llamas?");
                else speak("Listo " + un + ", te escucho.");
            }
        });
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this); recognizer.setRecognitionListener(this);
            speechIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH); speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); speechIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
            speechIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L);
        } catch (Throwable ignored) {}
    }
    private void triggerAlert(String msg) { try { ((Vibrator) getSystemService(VIBRATOR_SERVICE)).vibrate(VibrationEffect.createOneShot(1200, VibrationEffect.DEFAULT_AMPLITUDE)); } catch (Throwable ignored) {} speak("Atención " + prefs.getString("user_name", "Erick") + ", " + msg); }
    private void speak(String t) { runOnUiThread(() -> replyTxt.setText(t)); if (tts != null) { Bundle b = new Bundle(); b.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "u"); b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM); tts.speak(t, TextToSpeech.QUEUE_FLUSH, b, "u"); } }
    private void startListen() { if (isSpeaking || isPaused || isListening || recognizer == null) return; isListening = true; runOnUiThread(() -> { statusTxt.setText("ESCUCHANDO..."); micBtn.setText("ESCUCHANDO TU VOZ..."); }); try { recognizer.startListening(speechIntent); } catch (Throwable e) { isListening = false; } }
    @Override public void onResults(Bundle r) {
        isListening = false; ArrayList<String> m = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        String heard = (m != null && !m.isEmpty()) ? m.get(0).trim() : ""; if (heard.length() < 2) { if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 200); return; }
        String un = prefs.getString("user_name", "");
        if (un.isEmpty()) { String nm = heard.replaceAll("(?i).*(me llamo|soy|mi nombre es)\\s+", "").trim(); if (nm.matches("(?i)(eric|aric|erik|heric|erick).*")) nm = "Erick"; prefs.edit().putString("user_name", nm).apply(); userBadge.setText("Perfil: " + nm + " (toca para cambiar)"); speak("Mucho gusto " + nm + ", ¿en qué te ayudo?"); return; }
        statusTxt.setText("PROCESANDO: " + heard); askGemini(heard, un);
    }
    private void askGemini(String heard, String un) {
        new Thread(() -> {
            try {
                String prompt = "Asistente Bitácora para " + un + ". Usuario dijo: " + heard + ". Responde SOLO JSON: {\"accion\":\"agregar|borrar_todo|responder\",\"texto\":\"tarea corta\",\"segundos\":20,\"respuesta\":\"confirmacion corta a " + un + "\"}. Si dice 'en X segundos/minutos', calcula segundos exactos.";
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
                    int seg = Math.max(5, res.optInt("segundos", 20)); long tr = System.currentTimeMillis() + seg * 1000L;
                    JSONArray arr = new JSONArray(prefs.getString("tasks", "[]")); arr.put(new JSONObject().put("text", res.optString("texto", heard)).put("tr", tr)); prefs.edit().putString("tasks", arr.toString()).apply();
                    PendingIntent pi = PendingIntent.getBroadcast(this, (int)(tr % 100000), new Intent(this, AlarmReceiver.class).putExtra("MSG", res.optString("texto", heard)), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                    AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE); try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(tr, pi), pi); } catch (Throwable t) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, tr, pi); }
                }
                runOnUiThread(this::refreshList); speak(res.optString("respuesta", "Listo " + un + "."));
            } catch (Throwable e) { speak("Intenta de nuevo, " + un + "."); }
        }).start();
    }
    private void refreshList() {
        cardsBox.removeAllViews();
        try {
            JSONArray arr = new JSONArray(prefs.getString("tasks", "[]")), keep = new JSONArray(); long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i); long rem = (t.getLong("tr") - now) / 1000;
                if (rem <= 0) { triggerAlert(t.getString("text")); continue; }
                keep.put(t); TextView tv = new TextView(this); tv.setText(String.format(Locale.getDefault(), "⏳ %02d:%02d  •  %s", rem / 60, rem % 60, t.getString("text")));
                tv.setTextColor(Color.WHITE); tv.setTextSize(16); tv.setPadding(28, 24, 28, 24);
                tv.setBackground(chromeSlice(Color.parseColor("#181B24"), Color.parseColor("#2E3442"), Color.parseColor("#14171F"), Color.parseColor("#C86D7E"), 22));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 18); tv.setLayoutParams(lp); cardsBox.addView(tv);
            }
            prefs.edit().putString("tasks", keep.toString()).apply();
        } catch (Throwable ignored) {}
    }
    @Override protected void onNewIntent(Intent ni) { super.onNewIntent(ni); String am = ni != null ? ni.getStringExtra("ALARM_MSG") : null; if (am != null && !am.isEmpty()) triggerAlert(am); }
    @Override protected void onResume() { super.onResume(); isPaused = false; handler.post(ticker); if (!isSpeaking && !isListening) handler.postDelayed(this::startListen, 300); }
    @Override protected void onPause() { super.onPause(); isPaused = true; isListening = false; handler.removeCallbacks(ticker); try { if (recognizer != null) recognizer.cancel(); } catch (Throwable ignored) {} }
    @Override public void onError(int e) { isListening = false; if (!isPaused && !isSpeaking) handler.postDelayed(this::startListen, 300); }
    @Override public void onReadyForSpeech(Bundle p) {} @Override public void onBeginningOfSpeech() {} @Override public void onRmsChanged(float r) {} @Override public void onBufferReceived(byte[] b) {} @Override public void onEndOfSpeech() {} @Override public void onPartialResults(Bundle p) {} @Override public void onEvent(int t, Bundle p) {}
}
