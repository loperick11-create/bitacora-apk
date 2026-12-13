package com.bitacora.app;
import android.content.*;
import android.os.*;

public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bitacora:alarm");
        wl.acquire(15000);
        Intent s = new Intent(ctx, SpeakService.class);
        s.putExtra("msg", intent.getStringExtra("msg"));
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(s);
        else ctx.startService(s);
    }
}
