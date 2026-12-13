package com.bitacora.app;

import android.content.*;
import android.os.*;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bitacora:alarm");
            wl.acquire(15000);
        }
        Intent s = new Intent(context, SpeakService.class);
        s.putExtra("SPEAK_ALERT", intent.getStringExtra("MSG"));
        s.putExtra("TASK_ID", intent.getIntExtra("TASK_ID", -1));
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(s);
        else context.startService(s);
    }
}
