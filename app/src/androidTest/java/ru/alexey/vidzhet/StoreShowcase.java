package ru.alexey.vidzhet;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Calendar;

// Test-only sample records and screenshots. No code or example data is included in the release APK.
public final class StoreShowcase {
    static void capture(Instrumentation i, String name) throws Exception {
        i.waitForIdleSync();
        Thread.sleep(1200);
        Bitmap b = i.getUiAutomation().takeScreenshot();
        if (b == null) throw new IllegalStateException("Screenshot missing: " + name);
        try (FileOutputStream out = i.getTargetContext().openFileOutput("store-"+name+".png", Context.MODE_PRIVATE)) {
            if (!b.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IllegalStateException("Screenshot encoding");
        } finally { b.recycle(); }
    }
    static Activity open(Instrumentation i, Class<?> cls, String id) {
        Intent intent = new Intent(i.getTargetContext(), cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (id != null) intent.putExtra("id", id);
        return i.startActivitySync(intent);
    }
    static Birthdays.B person(String id, String name, int days) {
        Birthdays.B b = new Birthdays.B();
        Calendar d = Calendar.getInstance();
        d.add(Calendar.DAY_OF_MONTH, days);
        b.id=id; b.name=name; b.day=d.get(Calendar.DAY_OF_MONTH); b.month=d.get(Calendar.MONTH)+1;
        return b;
    }
    static void run(Instrumentation i) {
        Bundle result = new Bundle();
        Context c = i.getTargetContext();
        try {
            Birthdays.B marina = person("demo-marina", "Марина", 7);
            Birthdays.B alex = person("demo-alex", "Алексей", 16);
            ArrayList<Birthdays.B> people=new ArrayList<>();
            people.add(marina); people.add(alex);
            i.runOnMainSync(() -> {
                Birthdays.save(c, people);
                c.getSharedPreferences(ClockWidget.P,Context.MODE_PRIVATE).edit()
                    .putInt("alpha",100).putInt("clockSize",100).putInt("calendarSize",100)
                    .putBoolean("inlineBirthday",true).putBoolean("showCake",true)
                    .putBoolean("birthdaySeconds",true).commit();
            });
            for(int mode=0;mode<3;mode++) {
                c.getSharedPreferences(ClockWidget.P,Context.MODE_PRIVATE).edit().putInt("widgetMode",mode).commit();
                Activity activity=open(i,SettingsActivity.class,null);
                capture(i,"0"+(mode+1)+"-widget");
                i.runOnMainSync(activity::finish);
                i.waitForIdleSync();
            }
            Activity list=open(i,BirthdaysActivity.class,null);
            capture(i,"04-birthdays");
            i.runOnMainSync(list::finish);
            Activity edit=open(i,EditBirthdayActivity.class,marina.id);
            capture(i,"05-edit");
            i.runOnMainSync(edit::finish);
            Activity card=open(i,BirthdayCardActivity.class,marina.id);
            capture(i,"06-card");
            i.runOnMainSync(card::finish);
            result.putString("stream","PASS: six real application screenshots (test data)");
            i.finish(Activity.RESULT_OK,result);
        } catch(Throwable e) {
            result.putString("stream","FAIL: "+android.util.Log.getStackTraceString(e));
            i.finish(Activity.RESULT_CANCELED,result);
        }
    }
}
