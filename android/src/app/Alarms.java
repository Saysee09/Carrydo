package io.github.saysee09.carrydo;
import android.app.*; import android.content.*; import android.os.Build;
import org.json.*;

public class Alarms extends BroadcastReceiver {
  public void onReceive(Context c, Intent i) {
    if ("fire".equals(i.getAction()))
      show(c, i.getIntExtra("id", 0), i.getStringExtra("title"), i.getStringExtra("text"));
    else  // reboot, app update, or clock change: set everything again
      replace(c, prefs(c).getString("list", "[]"));
  }
  static SharedPreferences prefs(Context c) { return c.getSharedPreferences("alarms", 0); }

  static PendingIntent pending(Context c, int id, Intent i) {
    return PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  static synchronized void replace(Context c, String json) {
    AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
    Intent base = new Intent(c, Alarms.class).setAction("fire");
    for (int n = 0; n < prefs(c).getInt("count", 0); n++) am.cancel(pending(c, n, base));
    try {
      JSONArray a = new JSONArray(json);
      for (int n = 0; n < a.length(); n++) {
        JSONObject o = a.getJSONObject(n);
        if (o.getLong("at") <= System.currentTimeMillis()) continue;
        Intent i = new Intent(base).putExtra("id", n).putExtra("title", o.getString("title")).putExtra("text", o.getString("text"));
        PendingIntent p = pending(c, n, i);
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
          am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, o.getLong("at"), p);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, o.getLong("at"), p);
      }
      prefs(c).edit().putString("list", json).putInt("count", a.length()).apply();
    } catch (JSONException e) {}
  }

  static void show(Context c, int id, String title, String text) {
    NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
    Notification.Builder b;
    if (Build.VERSION.SDK_INT >= 26) {
      nm.createNotificationChannel(new NotificationChannel("reminders", "Reminders", NotificationManager.IMPORTANCE_HIGH));
      b = new Notification.Builder(c, "reminders");
    } else b = new Notification.Builder(c).setDefaults(Notification.DEFAULT_ALL);
    PendingIntent tap = PendingIntent.getActivity(c, 0, new Intent(c, Main.class), PendingIntent.FLAG_IMMUTABLE);
    nm.notify(id, b.setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(title)
        .setContentText(text).setContentIntent(tap).setAutoCancel(true).build());
  }
}
