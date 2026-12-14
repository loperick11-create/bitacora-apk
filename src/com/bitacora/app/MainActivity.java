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
    private static final String URL_B64 = "aHR0cHM6Ly9nZW5lcmF0aXZlbGFuZ3VhZ2UuZ29vZ2xlYXBpcy5jb20vdjFiZXRhL21vZGVscy9nZW1pbmktMi41LWZsYXNoOmdlbmVyYXRlQ29udGVudD9rZXk9";
    private TextView statusTxt, replyTxt, badgeTxt;
    private Button micBtn, clearBtn;
    private LinearLayout cardsBox;
    private SharedPreferences prefs;
    private SpeechRecognizer recognizer;
    private Intent speechIntent;
    private TextToSpeech tts;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isListening = false, isSpeaking = false, orderMode = false;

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
        if (!orderMode && !low.contains("bitacora") && !low.contains("bitácora") && !low.contains("aura")) {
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
    @Override public void onEndOfSpeech() { isListening = false; }
    @Override public void onError(int e) { isListening = false; if (!isSpeaking) handler.postDelayed(this::startListen, 200); }
    @Override public void onPartialResults(Bundle p) {}
    @Override public void onEvent(int t, Bundle p) {}
    @Override protected void onResume() { super.onResume(); handler.post(ticker); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(ticker); }
    @Override protected void onDestroy() { if (recognizer != null) recognizer.destroy(); if (tts != null) tts.shutdown(); super.onDestroy(); }
}
