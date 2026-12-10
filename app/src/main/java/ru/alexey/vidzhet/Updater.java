package ru.alexey.vidzhet;

import android.app.Activity;
import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;

// Store edition: no network or self-installation. Updates are handled by RuStore.
public class Updater {
    static long current(Context c) {
        try {
            android.content.pm.PackageInfo info = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        } catch (Exception e) { return 0; }
    }
    static boolean hasUpdate(Context c) { return false; }
    static void install(Activity a) {
        android.widget.Toast.makeText(a, "Обновления доступны через RuStore", android.widget.Toast.LENGTH_SHORT).show();
    }
    static LinearLayout versionRow(Activity a) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.VERTICAL);
        String version = "";
        try { version = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) {}
        TextView text = new TextView(a);
        text.setText("Версия " + version + " · Обновления через RuStore");
        text.setTextColor(0xFF9A9A9A);
        text.setTextSize(13);
        row.addView(text);
        return row;
    }
}
