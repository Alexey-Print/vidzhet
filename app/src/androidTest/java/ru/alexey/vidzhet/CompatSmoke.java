package ru.alexey.vidzhet;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import java.util.Calendar;
import java.util.Collections;

public class CompatSmoke extends Instrumentation {
    @Override public void onCreate(Bundle b) { super.onCreate(b); start(); }
    static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context c = getTargetContext();
            runOnMainSync(() -> {
                SharedPreferences p = c.getSharedPreferences(ClockWidget.P, Context.MODE_PRIVATE);
                Birthdays.B person = new Birthdays.B();
                Calendar tomorrow = Calendar.getInstance();
                tomorrow.add(Calendar.DAY_OF_MONTH, 1);
                person.name = "Тест";
                person.day = tomorrow.get(Calendar.DAY_OF_MONTH);
                person.month = tomorrow.get(Calendar.MONTH) + 1;
                Birthdays.save(c, Collections.singletonList(person));
                require(Birthdays.load(c).size() == 1, "Birthday save/load");
                for (int mode = 0; mode < 3; mode++) {
                    for (int size : new int[]{60, 100, 140}) {
                        for (boolean seconds : new boolean[]{false,true}) {
                            p.edit().putInt("widgetMode", mode).putInt("clockSize", size)
                                .putInt("calendarSize", size).putBoolean("birthdaySeconds", seconds)
                                .putBoolean("showSec", seconds).putBoolean("showCake", true)
                                .putBoolean("inlineBirthday", true).commit();
                            FrameLayout parent = new FrameLayout(c);
                            RemoteViews rv = ClockWidget.build(c, 300, 150);
                            View v = rv.apply(c, parent);
                            v.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(150, View.MeasureSpec.EXACTLY));
                            v.layout(0,0,300,150);
                            require(v.findViewById(R.id.left).getVisibility() == (mode==2?View.GONE:View.VISIBLE), "Calendar mode");
                            if (v.findViewById(R.id.right) != null)
                                require(v.findViewById(R.id.right).getVisibility() == (mode==1?View.GONE:View.VISIBLE), "Clock mode");
                            require(v.findViewById(R.id.c0) != null, "Calendar cells");
                            require(v.findViewById(R.id.inline_birthday).getVisibility() == (mode==1?View.GONE:View.VISIBLE), "Inline timer");
                            Bundle opts = new Bundle();
                            View countdown = BirthdayCountdownWidget.build(c,opts).apply(c,parent);
                            require(countdown.findViewById(R.id.birthday_timer).getVisibility() == (seconds?View.VISIBLE:View.GONE), "Countdown mode");
                            require(countdown.findViewById(R.id.birthday_status).getVisibility() == (seconds?View.GONE:View.VISIBLE), "Countdown status");
                        }
                    }
                }
                require(Updater.current(c)>0, "Version detection");
            });
            result.putString("stream", "PASS: widget modes, countdown, saved birthday and version check");
            finish(Activity.RESULT_OK, result);
        } catch(Throwable t) {
            result.putString("stream", "FAIL: "+android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
