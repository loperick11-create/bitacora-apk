package com.bitacora.app;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.*;
import android.text.Html;
import android.widget.*;
import org.json.*;

public class MainActivity extends Activity {
    private TextView statusTxt, replyTxt, listTxt;
    private Button micBtn, clearBtn;
    private SharedPreferences prefs;
    private Handler ticker = new Handler(Looper.getMainLooper());
    private BroadcastReceiver uiReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refreshUI(); }
    };

    private Runnable countTask = new Runnable() {
        @Override public void run() { refreshUI(); ticker.postDelayed(this, 1000); }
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
        title.setText("Bitácora IA • Pro");
        title.setTextColor(Color.parseColor("#5BC0BE"));
        title.setTextSize(24);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.setMargins(0, 24, 0, 24);
        btnRow.setLayoutParams(rowLp);

        micBtn = new Button(this);
        micBtn.setText("ACTIVAR MICRÓFONO");
        micBtn.setBackgroundColor(Color.parseColor("#1C7C54"));
        micBtn.setTextColor(Color.WHITE);
        micBtn.setTextSize(15);
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, -2, 2f);
        b1Lp.setMargins(0, 0, 12, 0);
        micBtn.setLayoutParams(b1Lp);
        micBtn.setOnClickListener(v -> startGuard());
        btnRow.addView(micBtn);

        clearBtn = new Button(this);
        clearBtn.setText("🗑️ BORRAR");
        clearBtn.setBackgroundColor(Color.parseColor("#3A506B"));
        clearBtn.setTextColor(Color.WHITE);
        clearBtn.setTextSize(14);
        clearBtn.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        clearBtn.setOnClickListener(v -> {
            prefs.edit().putString("tasks_json", "[" + "]").apply();
            refreshUI();
        });
        btnRow.addView(clearBtn);
        root.addView(btnRow);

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
        checkPerms();
    }

    private void checkPerms() {
        if (Build.VERSION.SDK_INT >= 23) {
            String[] p = Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}
                : new String[]{Manifest.permission.RECORD_AUDIO};
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(p, 1);
            }
        }
    }

    private void startGuard() {
        Intent i = new Intent(this, SpeakService.class).putExtra("FORCE_LISTEN", true);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
        refreshUI();
    }

    private void refreshUI() {
        String state = prefs.getString("mic_state", "IDLE");
        if ("LISTENING".equals(state)) {
            micBtn.setText("🔴 ESCUCHANDO...");
            micBtn.setBackgroundColor(Color.parseColor("#D90429"));
        } else if ("THINKING".equals(state)) {
            micBtn.setText("⏳ PENSANDO...");
            micBtn.setBackgroundColor(Color.parseColor("#2B2D42"));
        } else {
            micBtn.setText("🎙️ ACTIVAR / REINICIAR");
            micBtn.setBackgroundColor(Color.parseColor("#1C7C54"));
        }

        String name = prefs.getString("user_name", "");
        statusTxt.setText(name.isEmpty() ? "Listo para conocerte..." : "Asistente de " + name + " • En línea");
        replyTxt.setText("Bitácora: " + prefs.getString("last_reply", "Toca el botón verde para hablar."));

        try {
            JSONArray arr = new JSONArray(prefs.getString("tasks_json", "[" + "]"));
            if (arr.length() == 0) {
                listTxt.setText("Sin pendientes por ahora.");
                return;
            }
            StringBuilder html = new StringBuilder();
            long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i);
                html.append("• <b>").append(t.getString("text")).append("</b>");
                long due = t.optLong("due_ms", 0);
                if (due > 0) {
                    if (due <= now) { removeExpired(); return; } long rem = (due - now) / 1000;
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

    private void removeExpired() {
        try {
            JSONArray arr = new JSONArray(prefs.getString("tasks_json", "[" + "]")), up = new JSONArray();
            long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.getJSONObject(i);
                long d = t.optLong("due_ms", 0);
                if (d == 0 || d > now) up.put(t);
            }
            prefs.edit().putString("tasks_json", up.toString()).apply();
            refreshUI();
        } catch (Exception ignored) {}
    }

    @Override protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(uiReceiver, new IntentFilter("com.bitacora.UPDATE_UI"), RECEIVER_NOT_EXPORTED);
        else registerReceiver(uiReceiver, new IntentFilter("com.bitacora.UPDATE_UI"));
        ticker.post(countTask);
    }

    @Override protected void onPause() {
        super.onPause();
        ticker.removeCallbacks(countTask);
        try { unregisterReceiver(uiReceiver); } catch (Exception ignored) {}
    }
}
