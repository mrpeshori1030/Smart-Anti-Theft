package com.smart.antitheft;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.telephony.TelephonyManager;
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
    private static final long HEARTBEAT_INTERVAL_MS = 30 * 60 * 1000L; // Har 30 minute baad pakka email
    private static final float MOVEMENT_THRESHOLD_METERS = 25.0f; // Har 25 meter door jane par foran email!
    private static final long MIN_DISPATCH_GAP_MS = 12 * 1000L; // Gaadi mein tez safar ke liye sirf 12s protection gap

    private FusedLocationProviderClient fusedLocationClient;
    private Location lastReportedLocation = null;
    private Location lastKnownBestLocation = null;
    private volatile boolean isSendingEmail = false;
    private boolean initialEmailSent = false;
    private long lastEmailSentTimestamp = 0;
    private boolean wasSimPresent = true;
    private PowerManager.WakeLock wakeLock;

    private final BroadcastReceiver simAndNetReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || intent.getAction() == null) return;
            String action = intent.getAction();

            if ("android.intent.action.SIM_STATE_CHANGED".equals(action)) {
                TelephonyManager tm = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
                int state = (tm != null) ? tm.getSimState() : TelephonyManager.SIM_STATE_UNKNOWN;
                if (state == TelephonyManager.SIM_STATE_ABSENT && wasSimPresent) {
                    wasSimPresent = false;
                    Location loc = (lastKnownBestLocation != null) ? lastKnownBestLocation : getFallbackLocation();
                    savePinToOfflineBlackbox(loc, "SIM CARD REMOVED!");
                    flushOfflineQueueOrSendNow(loc, "URGENT: SIM CARD REMOVED! ALL SAVED PINS ATTACHED", 0);
                } else if (state == TelephonyManager.SIM_STATE_READY) {
                    wasSimPresent = true;
                }
            } else if (ConnectivityManager.CONNECTIVITY_ACTION.equals(action)) {
                if (isInternetAvailable() && hasPendingOfflinePins()) {
                    Location loc = (lastKnownBestLocation != null) ? lastKnownBestLocation : getFallbackLocation();
                    flushOfflineQueueOrSendNow(loc, "INTERNET RESTORED — OFFLINE GPS ROUTE DUMP", 0);
                }
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(1001, buildNotification("PESHAWAR SHIELD • 25M LIVE + 30-MIN GUARD ARMED"));

        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartAntiTheft::LifetimeWakeLock");
            wakeLock.acquire();
        }

        IntentFilter filter = new IntentFilter();
        filter.addAction("android.intent.action.SIM_STATE_CHANGED");
        filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        registerReceiver(simAndNetReceiver, filter);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        startContinuousLocationUpdates();
        scheduleNextExactAlarm(8 * 1000L); // Pehla confirmation email 8 second mein!
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        if (!prefs.getBoolean("lifetime_active", false)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        startForeground(1001, buildNotification("PESHAWAR SHIELD • 25M LIVE + 30-MIN GUARD ARMED"));

        if (intent != null && "ACTION_HEARTBEAT_30MIN".equals(intent.getAction())) {
            triggerForcedHeartbeatEmail();
            scheduleNextExactAlarm(HEARTBEAT_INTERVAL_MS);
        } else {
            scheduleNextExactAlarm(8 * 1000L);
        }

        return START_STICKY;
    }

    @SuppressLint("MissingPermission")
    private void startContinuousLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        // Har 10 second baad high-accuracy GPS check (gaadi aur paidal dono ke liye)
        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10 * 1000L)
                .setMinUpdateIntervalMillis(5 * 1000L)
                .setMinUpdateDistanceMeters(5.0f)
                .build();

        fusedLocationClient.requestLocationUpdates(request, new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                Location fresh = locationResult.getLastLocation();
                if (fresh != null) {
                    lastKnownBestLocation = fresh;
                    evaluateMovementAndHeartbeat(fresh);
                }
            }
        }, Looper.getMainLooper());
    }

    @SuppressLint("MissingPermission")
    private void triggerForcedHeartbeatEmail() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            lastEmailSentTimestamp = System.currentTimeMillis();
            flushOfflineQueueOrSendNow(null, "30-MINUTE HEARTBEAT — SHIELD ACTIVE", 0);
            return;
        }

        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener(location -> {
                    Location current = (location != null) ? location : getFallbackLocation();
                    sendHeartbeatNow(current);
                })
                .addOnFailureListener(e -> sendHeartbeatNow(getFallbackLocation()));
    }

    private void sendHeartbeatNow(Location current) {
        long now = System.currentTimeMillis();
        lastEmailSentTimestamp = now;
        if (current != null) {
            lastKnownBestLocation = current;
            lastReportedLocation = current;
            savePinToOfflineBlackbox(current, "30-MIN HEARTBEAT");
        }
        String subject = !initialEmailSent
                ? "SHIELD ARMED — BASELINE PIN-POINT LOCATION"
                : "30-MINUTE SCHEDULED REPORT — DEVICE ACTIVE";
        initialEmailSent = true;
        flushOfflineQueueOrSendNow(current, subject, 0);
    }

    private void evaluateMovementAndHeartbeat(Location current) {
        long now = System.currentTimeMillis();

        // 1. Pehla email jab shield abhi ON kiya ho
        if (!initialEmailSent) {
            initialEmailSent = true;
            lastReportedLocation = current;
            lastEmailSentTimestamp = now;
            savePinToOfflineBlackbox(current, "BASELINE ARMED");
            flushOfflineQueueOrSendNow(current, "SHIELD ARMED — BASELINE PIN-POINT LOCATION", 0);
            return;
        }

        // 2. Har 30 minute baad pakka email (chahe device bilkul na hile — backup timer agar Doze delay kare)
        if (now - lastEmailSentTimestamp >= HEARTBEAT_INTERVAL_MS) {
            lastReportedLocation = current;
            lastEmailSentTimestamp = now;
            savePinToOfflineBlackbox(current, "30-MIN HEARTBEAT");
            flushOfflineQueueOrSendNow(current, "30-MINUTE SCHEDULED REPORT — DEVICE ACTIVE", 0);
            return;
        }

        // 3. Agar internet wapas aaya ho aur purani offline pins jama hon to foran bhej dein
        if (isInternetAvailable() && hasPendingOfflinePins()) {
            flushOfflineQueueOrSendNow(current, "OFFLINE SAVED PINS + LIVE LOCATION", 0);
            return;
        }

        // 4. Har 25 meter door jane par foran pin-point email (gaadi ho ya paidal)
        if (lastReportedLocation != null) {
            float distanceMoved = lastReportedLocation.distanceTo(current);
            if (distanceMoved >= MOVEMENT_THRESHOLD_METERS && current.getAccuracy() <= 55.0f) {
                if (now - lastEmailSentTimestamp >= MIN_DISPATCH_GAP_MS) {
                    int moved = Math.round(distanceMoved);
                    lastReportedLocation = current;
                    lastEmailSentTimestamp = now;
                    savePinToOfflineBlackbox(current, "MOVED " + moved + "m");
                    flushOfflineQueueOrSendNow(current, "URGENT 25M+ MOVE ALERT (" + moved + "m)", moved);
                }
            }
        } else {
            lastReportedLocation = current;
        }
    }

    private void savePinToOfflineBlackbox(Location loc, String tag) {
        if (loc == null) return;
        SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        String existing = prefs.getString("offline_gps_blackbox", "");
        String timeNow = new SimpleDateFormat("dd-MMM hh:mm:ss a", Locale.getDefault()).format(new Date());
        String entry = "• [" + timeNow + "] (" + tag + ") -> https://maps.google.com/?q="
                + loc.getLatitude() + "," + loc.getLongitude() + "\n";

        String updated = existing + entry;
        if (updated.length() > 4000) {
            updated = updated.substring(updated.length() - 4000);
        }
        prefs.edit().putString("offline_gps_blackbox", updated).apply();
    }

    private boolean hasPendingOfflinePins() {
        String queue = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE)
                .getString("offline_gps_blackbox", "");
        return !queue.isEmpty();
    }

    private boolean isInternetAvailable() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Network nw = cm.getActiveNetwork();
                if (nw == null) return false;
                NetworkCapabilities actNw = cm.getNetworkCapabilities(nw);
                return actNw != null && (actNw.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                        || actNw.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        || actNw.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
            } else {
                android.net.NetworkInfo info = cm.getActiveNetworkInfo();
                return info != null && info.isConnected();
            }
        } catch (Exception e) {
            return false;
        }
    }

    private void flushOfflineQueueOrSendNow(Location loc, String alertStatus, int movedMeters) {
        if (!isInternetAvailable()) return;
        if (isSendingEmail) return;
        isSendingEmail = true;

        new Thread(() -> {
            PowerManager.WakeLock sendLock = null;
            try {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    sendLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SmartAntiTheft::UrgentEmailLock");
                    sendLock.acquire(30 * 1000L);
                }

                SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
                String sender = prefs.getString("sender_gmail", "");
                String receiver = prefs.getString("receiver_gmail", sender);
                String appPass = prefs.getString("app_password", "");
                String user = prefs.getString("username", "Citizen / Officer");
                String savedHistory = prefs.getString("offline_gps_blackbox", "");

                if (sender.isEmpty() || appPass.isEmpty()) return;

                String timeNow = new SimpleDateFormat("dd-MMM-yyyy hh:mm:ss a", Locale.getDefault()).format(new Date());
                String movementLine = (movedMeters > 0)
                        ? "Movement Alert: Device moved " + movedMeters + " meters from last pin!\n"
                        : "Schedule Status: Active (Alerts every 25m move + every 30 min guaranteed)\n";

                String mapSection;
                if (loc != null) {
                    double lat = loc.getLatitude();
                    double lon = loc.getLongitude();
                    float acc = loc.getAccuracy();
                    String speedInfo = loc.hasSpeed() ? (" | Speed: " + Math.round(loc.getSpeed() * 3.6f) + " km/h") : "";
                    mapSection = "PIN-POINT GOOGLE MAPS LOCATION:\nhttps://maps.google.com/?q=" + lat + "," + lon + "\n"
                            + "Coordinates: " + lat + ", " + lon + " (Accuracy: " + Math.round(acc) + "m" + speedInfo + ")\n";
                } else {
                    mapSection = "GPS Signal Searching — 30-Min Heartbeat Active.\n";
                }

                String historyBlock = savedHistory.isEmpty() ? ""
                        : "\nGPS ROUTE / BLACKBOX LOG:\n" + savedHistory + "\n";

                String body = "PESHAWAR SECURITY COMMAND — LIVE ANTI-THEFT REPORT\n"
                        + "==================================================\n"
                        + "STATUS: " + alertStatus + "\n"
                        + "Owner / Officer: " + user + "\n"
                        + "Device Model: " + Build.MANUFACTURER.toUpperCase() + " " + Build.MODEL + "\n"
                        + "Time: " + timeNow + "\n"
                        + movementLine + "\n"
                        + mapSection
                        + historyBlock
                        + "==================================================\n"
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
                message.setSubject(alertStatus + " — " + user + " (" + timeNow + ")");
                message.setText(body);

                Transport.send(message);
                prefs.edit().remove("offline_gps_blackbox").apply();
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
            intent.setAction("ACTION_HEARTBEAT_30MIN");
            PendingIntent pi = PendingIntent.getService(
                    this, 2002, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            if (am != null) {
                long triggerAt = SystemClock.elapsedRealtime() + delayMs;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (am.canScheduleExactAlarms()) {
                        am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
                    } else {
                        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
                } else {
                    am.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
                }
            }
        } catch (Exception ignored) {}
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

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        if (prefs.getBoolean("lifetime_active", false)) {
            scheduleNextExactAlarm(1500L);
        }
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        try { unregisterReceiver(simAndNetReceiver); } catch (Exception ignored) {}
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
