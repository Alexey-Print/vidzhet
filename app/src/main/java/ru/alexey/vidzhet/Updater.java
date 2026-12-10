package ru.alexey.vidzhet;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

// Store edition: no network requests, no APK download or installer.
public class Updater {
    static final String STORE_URL = "https://www.rustore.ru/catalog/app/" + BuildConfig.APPLICATION_ID;
    static long current(Context c) {
        try {
            android.content.pm.PackageInfo info = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        } catch (Exception e) { return 0; }
    }
    static boolean hasUpdate(Context c) { return false; }
    static android.widget.LinearLayout versionRow(Activity a) {
        android.widget.LinearLayout vr = new android.widget.LinearLayout(a);
        vr.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.TextView vt = new android.widget.TextView(a);
        String ver = "";
        try { ver = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) {}
        vt.setText("Версия " + ver + " · Обновления через RuStore");
        vt.setTextColor(0xFF9A9A9A);
        vt.setTextSize(13);
        vr.addView(vt);
        return vr;
    }
}
