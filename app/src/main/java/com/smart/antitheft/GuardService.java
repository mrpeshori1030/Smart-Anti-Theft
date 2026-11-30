package com.smart.antitheft;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Properties;
import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

public class GuardService extends Service {

    private static final String CHANNEL_ID = "PeshawarShieldLifetimeChannel";
    private static final long INTERVAL_MS = 3 * 60 * 1000L; // Har 3 minute baad pakka email
    private FusedLocationProviderClient fusedLocationClient;
    private Location lastKnownBestLocation = null;
    private volatile boolean isSendingEmail = false;
    private PowerManager.WakeLock wakeLock;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(1001, buildNotification("PESHAWAR SHIELD • LIFETIME GPS ACTIVE"));

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartAntiTheft::LifetimeWakeLock");
            wakeLock.acquire();
        }

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        startContinuousLocationUpdates();
        scheduleNextExactAlarm(10 * 1000L); // Pehla email sirf 10 second mein!
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        if (!prefs.getBoolean("lifetime_active", false)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        startForeground(1001, buildNotification("PESHAWAR SHIELD • LIFETIME GPS ACTIVE"));

        if (intent != null && "ACTION_SEND_GPS_NOW".equals(intent.getAction())) {
            fetchLocationAndDispatchEmail();
            scheduleNextExactAlarm(INTERVAL_MS);
        } else {
            scheduleNextExactAlarm(10 * 1000L);
        }

        return START_STICKY;
    }

    @SuppressLint("MissingPermission")
    private void startContinuousLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 60 * 1000L)
                .setMinUpdateIntervalMillis(30 * 1000L)
                .build();

        fusedLocationClient.requestLocationUpdates(request, new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                if (locationResult.getLastLocation() != null) {
                    lastKnownBestLocation = locationResult.getLastLocation();
                }
            }
        }, Looper.getMainLooper());
    }

    @SuppressLint("MissingPermission")
    private void fetchLocationAndDispatchEmail() {
        if (isSendingEmail) return;

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            sendEmailInBackground(null);
            return;
        }

        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener(location -> {
                    if (location != null) {
                        lastKnownBestLocation = location;
                        sendEmailInBackground(location);
                    } else {
                        sendEmailInBackground(getFallbackLocation());
                    }
                })
                .addOnFailureListener(e -> sendEmailInBackground(getFallbackLocation()));
    }

    @SuppressLint("MissingPermission")
    private Location getFallbackLocation() {
        if (lastKnownBestLocation != null) return lastKnownBestLocation;
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            if (lm != null) {
                Location gps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                if (gps != null) return gps;
                Location net = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                if (net != null) return net;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void sendEmailInBackground(Location loc) {
        if (isSendingEmail) return;
        isSendingEmail = true;

        new Thread(() -> {
            PowerManager.WakeLock sendLock = null;
            try {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    sendLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartAntiTheft::EmailDispatchLock");
                    sendLock.acquire(30 * 1000L);
                }

                SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
                String sender = prefs.getString("sender_gmail", "");
                String receiver = prefs.getString("receiver_gmail", sender);
                String appPass = prefs.getString("app_password", "");
                String user = prefs.getString("username", "Citizen / Officer");

                if (sender.isEmpty() || appPass.isEmpty()) return;

                String timeNow = new SimpleDateFormat("dd-MMM-yyyy hh:mm:ss a", Locale.getDefault()).format(new Date());
                String mapSection;
                if (loc != null) {
                    double lat = loc.getLatitude();
                    double lon = loc.getLongitude();
                    float acc = loc.getAccuracy();
                    mapSection = "LIVE GOOGLE MAPS LINK:\nhttps://maps.google.com/?q=" + lat + "," + lon + "\n\n"
                            + "Coordinates: " + lat + ", " + lon + "\n"
                            + "GPS Accuracy: " + Math.round(acc) + " meters";
                } else {
                    mapSection = "GPS Signal Searching (Device indoors) — Tracking Active.";
                }

                String body = "PESHAWAR SECURITY COMMAND — LIVE ANTI-THEFT REPORT\n"
                        + "--------------------------------------------------\n"
                        + "Owner / Officer: " + user + "\n"
                        + "Device Model: " + Build.MANUFACTURER.toUpperCase() + " " + Build.MODEL + "\n"
                        + "Time: " + timeNow + "\n"
                        + "Shield Status: LIFETIME ARMED (24/7)\n\n"
                        + mapSection + "\n"
                        + "--------------------------------------------------\n"
                        + "Powered by Smart Anti-Theft Pro (Peshawar)";

                Properties props = new Properties();
                props.put("mail.smtp.auth", "true");
                props.put("mail.smtp.starttls.enable", "true");
                props.put("mail.smtp.host", "smtp.gmail.com");
                props.put("mail.smtp.port", "587");
                props.put("mail.smtp.connectiontimeout", "15000");
                props.put("mail.smtp.timeout", "15000");

                Session session = Session.getInstance(props, new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(sender, appPass);
                    }
                });

                Message message = new MimeMessage(session);
                message.setFrom(new InternetAddress(sender));
                message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(receiver));
                message.setSubject("PESHAWAR SHIELD LIVE GPS — " + user + " (" + timeNow + ")");
                message.setText(body);

                Transport.send(message);
            } catch (Exception ignored) {
            } finally {
                isSendingEmail = false;
                if (sendLock != null && sendLock.isHeld()) {
                    try { sendLock.release(); } catch (Exception ignored) {}
                }
            }
        }).start();
    }

    private void scheduleNextExactAlarm(long delayMs) {
        try {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            Intent intent = new Intent(this, GuardService.class);
            intent.setAction("ACTION_SEND_GPS_NOW");
            PendingIntent pi = PendingIntent.getService(
                    this, 2002, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            if (am != null) {
                long triggerAt = SystemClock.elapsedRealtime() + delayMs;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
                } else {
                    am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
                }
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Agar koi recent apps se swipe karke band kare to 1 second mein dobara zinda ho jaye
        SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        if (prefs.getBoolean("lifetime_active", false)) {
            scheduleNextExactAlarm(1500L);
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        if (prefs.getBoolean("lifetime_active", false)) {
            scheduleNextExactAlarm(2000L);
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            try { wakeLock.release(); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Smart Anti-Theft Pro")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_vault_shield)
                .setContentIntent(pi)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Peshawar Lifetime Security Shield", NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
