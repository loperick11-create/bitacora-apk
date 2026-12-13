package com.bitacora.app;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.*;
import android.text.Html;
import android.view.View;
import android.widget.*;
import org.json.*;

public class MainActivity extends Activity {
    private TextView statusTxt, replyTxt, listTxt;
    private Button micBtn;
    private SharedPreferences prefs;
    private Handler ticker = new Handler(Looper.getMainLooper());
    private BroadcastReceiver uiReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refreshUI(); }
    };

    private Runnable countTask = new Runnable() {
        @Override public void run() {
            refreshUI();
            ticker.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("bitacora_prefs", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B132B"));
        root.setPadding(45, 50, 45, 45);

        TextView title = new TextView(this);
        title.setText("Bitácora IA • v3.2");
        title.setTextColor(Color.parseColor("#5BC0BE"));
        title.setTextSize(24);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        micBtn = new Button(this);
        micBtn.setText("ACTIVAR MICRÓFONO");
        micBtn.setBackgroundColor(Color.parseColor("#1C7C54"));
        micBtn.setTextColor(Color.WHITE);
        micBtn.setTextSize(16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 28, 0, 28);
        micBtn.setLayoutParams(lp);
        micBtn.setOnClickListener(v -> startGuard());
        root.addView(micBtn);

        statusTxt = new TextView(this);
        statusTxt.setTextColor(Color.WHITE);
        statusTxt.setTextSize(17);
        statusTxt.setTypeface(null, Typeface.BOLD);
        root.addView(statusTxt);

        replyTxt = new TextView(this);
        replyTxt.setTextColor(Color.parseColor("#A9BCD0"));
        replyTxt.setTextSize(14);
        replyTxt.setPadding(0, 8, 0, 24);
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
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); i.putExtra("FORCE_LISTEN", true);
        else startService(i);
        micBtn.setText("EN GUARDIA • DI BITÁCORA");
        refreshUI();
    }

    private void refreshUI() {
        String name = prefs.getString("user_name", "");
        statusTxt.setText(name.isEmpty() ? "Listo para escucharte..." : "En guardia (" + name + ") • Di Bitácora");
        replyTxt.setText("Bitácora: " + prefs.getString("last_reply", "Toca Activar Micrófono para iniciar."));

        try {
            JSONArray arr = new JSONArray(prefs.getString("tasks_json", "[]"));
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
                    long rem = Math.max(0, (due - now) / 1000);
                    long d = rem / 86400;
                    long h = (rem % 86400) / 3600;
                    long m = (rem % 3600) / 60;
                    long s = rem % 60;
                    String clock = d > 0
                        ? String.format("%dd %02dh %02dm %02ds", d, h, m, s)
                        : (h > 0 ? String.format("%02dh %02dm %02ds", h, m, s) : String.format("%02dm %02ds", m, s));
                    html.append("<br><small><font color='#5BC0BE'>&nbsp;&nbsp;⏱ ").append(clock).append("</font></small>");
                }
                html.append("<br><br>");
            }
            listTxt.setText(Html.fromHtml(html.toString()));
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
