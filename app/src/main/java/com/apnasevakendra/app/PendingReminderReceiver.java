package com.apnasevakendra.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

public class PendingReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        try {
            JSONArray customers = new JSONArray(context.getSharedPreferences("MainActivity", Context.MODE_PRIVATE).getString("customers", "[]"));
            int pending = 0, dues = 0;
            for (int i=0; i<customers.length(); i++) {
                JSONObject o=customers.optJSONObject(i);
                if (o!=null && !"Completed".equals(o.optString("status","Pending"))) pending++;
                if (o!=null && o.optDouble("due",0)>0) dues++;
            }
            if (pending==0 && dues==0) return;
            String channel="asdk_daily_reminders";
            NotificationManager nm=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT>=26) nm.createNotificationChannel(new NotificationChannel(channel,"Daily business reminders",NotificationManager.IMPORTANCE_DEFAULT));
            Intent open=new Intent(context,MainActivity.class);
            PendingIntent pi=PendingIntent.getActivity(context,9002,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,channel):new Notification.Builder(context);
            b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Apna Seva Kendra • Daily Reminder")
             .setContentText(pending+" pending jobs • "+dues+" customers with payment due")
             .setStyle(new Notification.BigTextStyle().bigText("You have "+pending+" unfinished jobs and "+dues+" customers with outstanding payments. Open the app to follow up."))
             .setAutoCancel(true).setContentIntent(pi);
            nm.notify(9001,b.build());
        } catch(Exception ignored) {}
    }
}