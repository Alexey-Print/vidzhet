package ru.alexey.vidzhet;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

public class BirthdayIconWidget extends AppWidgetProvider {
    static PendingIntent open(Context c) {
        Intent i = new Intent(c, BirthdaysActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return PendingIntent.getActivity(c, 71, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.birthday_icon);
            v.setOnClickPendingIntent(R.id.birthday_icon_root, open(c));
            m.updateAppWidget(id, v);
        }
    }
}
