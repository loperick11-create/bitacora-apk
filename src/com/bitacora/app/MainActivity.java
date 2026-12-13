package com.bitacora.app;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.os.*;
import android.speech.*;
import android.speech.tts.*;
import android.widget.*;
import java.util.*;
import java.util.regex.*;

public class MainActivity extends Activity implements RecognitionListener {
    private SpeechRecognizer sr;
    private TextToSpeech tts;
    private TextView txtEstado, txtSub, txtLista;
    private Button btnMic;
    private SharedPreferences prefs;
    private boolean activo = false, hablando = false, pidiendoNombre = false, esperandoOrden = false;
    private final List<String> pendientes = new ArrayList<>();
    private long ultimoVence = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("bitacora", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(MainActivity.this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0F172A"));
        root.setPadding(40, 60, 40, 40);

        TextView title = new TextView(MainActivity.this);
        title.setText("Bitácora IA");
        title.setTextColor(Color.parseColor("#38BDF8"));
        title.setTextSize(26);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        btnMic = new Button(MainActivity.this);
        btnMic.setText("ACTIVAR MICRÓFONO");
        btnMic.setTextColor(Color.WHITE);
        btnMic.setBackgroundColor(Color.parseColor("#0284C7"));
        btnMic.setTextSize(18);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 180);
        lp.setMargins(0, 40, 0, 30);
        btnMic.setLayoutParams(lp);
        btnMic.setOnClickListener(new android.view.View.OnClickListener() { public void onClick(android.view.View v) { toggleMic(); } });
        root.addView(btnMic);

        txtEstado = new TextView(MainActivity.this);
        txtEstado.setText("Toca el botón para iniciar");
        txtEstado.setTextColor(Color.WHITE);
        txtEstado.setTextSize(19);
        txtEstado.setTypeface(null, Typeface.BOLD);
        root.addView(txtEstado);

        txtSub = new TextView(MainActivity.this);
        txtSub.setText("Funciona incluso con pantalla apagada.");
        txtSub.setTextColor(Color.parseColor("#94A3B8"));
        txtSub.setTextSize(15);
        txtSub.setPadding(0, 12, 0, 30);
        root.addView(txtSub);

        txtLista = new TextView(MainActivity.this);
        txtLista.setText("Sin pendientes activos");
        txtLista.setTextColor(Color.parseColor("#E2E8F0"));
        txtLista.setTextSize(17);
        root.addView(txtLista);

        setContentView(root);
        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() { public void onInit(int s) { if (s == TextToSpeech.SUCCESS) { tts.setLanguage(new Locale("es", "MX")); tts.setSpeechRate(0.95f); } } });
        pedirPermisos();
    }

    private void pedirPermisos() {
        List<String> p = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            p.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            p.add("android.permission.POST_NOTIFICATIONS");
        if (!p.isEmpty()) requestPermissions(p.toArray(new String[0]), 1);
    }

    private void toggleMic() {
        if (activo) {
            activo = false;
            if (sr != null) sr.destroy();
            btnMic.setBackgroundColor(Color.parseColor("#0284C7"));
            btnMic.setText("ACTIVAR MICRÓFONO");
            txtEstado.setText("Micrófono pausado");
            return;
        }
        activo = true;
        btnMic.setBackgroundColor(Color.parseColor("#059669"));
        btnMic.setText("EN GUARDIA • DI BITÁCORA");
        String user = prefs.getString("user", "");
        if (user.isEmpty()) {
            pidiendoNombre = true;
            esperandoOrden = true;
            hablar("Hola, soy Bitácora. ¿Cómo te llamas?");
        } else {
            txtEstado.setText("En guardia (" + user + ") • Di Bitácora");
            iniciarEscucha();
        }
    }

    private void hablar(String texto) {
        hablando = true;
        txtSub.setText("Bitácora: " + texto);
        if (sr != null) { try { sr.cancel(); } catch (Exception ignored) {} }
        tts.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "msg");
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() { hablando = false; if (activo) iniciarEscucha(); } }, Math.max(2200, texto.length() * 80L));
    }

    private void iniciarEscucha() {
        if (!activo || hablando) return;
        runOnUiThread(new Runnable() { public void run() {
            try {
                if (sr != null) sr.destroy();
                sr = SpeechRecognizer.createSpeechRecognizer(MainActivity.this);
                sr.setRecognitionListener(MainActivity.this);
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX");
                sr.startListening(i);
            } catch (Exception e) {
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() { iniciarEscucha(); } }, 600);
            }
        } });
    }
    @Override
    public void onResults(Bundle results) {
        ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (list != null && !list.isEmpty()) procesarTexto(list.get(0));
        else if (activo && !hablando) iniciarEscucha();
    }

    private void procesarTexto(String raw) {
        String low = raw.toLowerCase(Locale.ROOT);
        String user = prefs.getString("user", "");
        if (pidiendoNombre) {
            pidiendoNombre = false; esperandoOrden = false;
            String limpio = raw.replaceAll("(?i)^.*?(me llamo|soy|mi nombre es)\\s+", "").replaceAll("[^a-zA-ZáéíóúÁÉÍÓÚñÑ]", "").trim();
            if (limpio.isEmpty()) limpio = "Amigo";
            user = limpio.substring(0, 1).toUpperCase(Locale.ROOT) + limpio.substring(1).toLowerCase(Locale.ROOT);
            prefs.edit().putString("user", user).apply();
            txtEstado.setText("En guardia (" + user + ") • Di Bitácora");
            hablar("Mucho gusto, " + user + ". Ya estoy lista para ayudarte, solo di Bitácora cuando me necesites.");
            return;
        }

        boolean wake = low.contains("bitácora") || low.contains("bitacora");
        if (!wake && !esperandoOrden) { iniciarEscucha(); return; }
        String resto = raw.replaceAll("(?i)^.*?bit[aá]cora[\\s,.:]*", "").trim();
        txtSub.setText("Tú: " + raw);

        if (wake && resto.isEmpty()) {
            esperandoOrden = true;
            btnMic.setBackgroundColor(Color.parseColor("#DC2626"));
            txtEstado.setText("Te escucho, " + user + "...");
            hablar("¿Qué pasó, " + user + "?");
            return;
        }

        esperandoOrden = false;
        btnMic.setBackgroundColor(Color.parseColor("#059669"));
        txtEstado.setText("En guardia (" + user + ") • Di Bitácora");

        String norm = resto.toLowerCase(Locale.ROOT)
            .replace("veinte", "20").replace("quince", "15").replace("diez", "10").replace("treinta", "30").replace("cuarenta", "40")
            .replaceAll("esos \\d+ segundos", "")
            .replaceAll("despu[eé]s de que (?:pase|acabe|termine)(?: ese tiempo)?|cuando (?:pase|acabe|termine)(?: ese tiempo)?|y despu[eé]s|despu[eé]s de|despu[eé]s|y luego|luego|la segunda(?: es)?|en otros?", " || ");

        String[] partes = norm.split("\\|\\|");
        long now = System.currentTimeMillis();
        long base = (ultimoVence > now && (norm.contains("||") || low.contains("despu"))) ? ultimoVence : now;
        int count = 0;

        for (String p : partes) {
            String cl = p.trim();
            if (cl.length() < 4) continue;
            int seg = 20;
            Matcher m = Pattern.compile("(\\d+)\\s*(seg|min|hor)").matcher(cl);
            if (m.find()) {
                int n = Integer.parseInt(m.group(1));
                String u = m.group(2);
                seg = u.startsWith("s") ? n : (u.startsWith("h") ? n * 3600 : n * 60);
            }
            String tar = cl.replaceAll("(?:en\\s+)?\\d+\\s*(?:segundos?|segs?|minutos?|mins?|horas?|hrs?)", "")
                .replaceAll("^.*?(?:recu[eé]rdame|acu[eé]rdame|ap[uú]ntame|av[ií]same|tengo que|necesito|debo|quiero|la primera es)\\s*", "")
                .replaceAll("\\b(?:okay|ok|por favor|oye|mira)\\b", "")
                .replaceAll("^(?:que|y|de|para|es|una)[\\s,.:]+", "")
                .replaceAll("\\bmi\\b", "tu").replaceAll("\\bmis\\b", "tus").trim();

            if (tar.length() >= 4) {
                base += seg * 1000L;
                ultimoVence = base;
                programarAlarmaNativa(base, user + ", ya es hora de " + tar + ".");
                pendientes.add("• " + tar);
                count++;
            }
        }

        if (count > 0) {
            txtLista.setText(String.join("\n", pendientes));
            hablar("Perfecto, " + user + ", " + (count > 1 ? "ambas tareas anotadas." : "anotado."));
        } else {
            iniciarEscucha();
        }
    }

    private void programarAlarmaNativa(long triggerMs, String mensaje) {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        Intent i = new Intent(this, AlarmReceiver.class);
        i.putExtra("msg", mensaje);
        PendingIntent pi = PendingIntent.getBroadcast(this, (int) (triggerMs % 100000), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Build.VERSION.SDK_INT >= 23) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi);
        else am.setExact(AlarmManager.RTC_WAKEUP, triggerMs, pi);
    }

    @Override public void onError(int e) { if (activo && !hablando) new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() { iniciarEscucha(); } }, 400); }
    @Override public void onReadyForSpeech(Bundle p) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float r) {}
    @Override public void onBufferReceived(byte[] b) {}
    @Override public void onEndOfSpeech() {}
    @Override public void onPartialResults(Bundle p) {}
    @Override public void onEvent(int t, Bundle p) {}
}
