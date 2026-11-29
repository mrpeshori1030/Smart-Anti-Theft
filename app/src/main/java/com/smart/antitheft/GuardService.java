package com.smart.antitheft;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import androidx.core.app.ActivityCompat;
import com.google.android.gms.location.FusedLocationProviderClient;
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
    private static final String CHANNEL_ID = "SmartAntiTheftGuard";
    private BroadcastReceiver powerGuardReceiver;
    private FusedLocationProviderClient fusedLocationClient;
    private Handler locationHandler = new Handler(Looper.getMainLooper());
    private static final long FIVE_MINUTES = 5 * 60 * 1000;

    private final Runnable autoLocationTask = new Runnable() {
        @Override
        public void run() {
            fetchAndDispatchPinLocation("5-MINUTE AUTO LIVE GPS PIN");
            locationHandler.postDelayed(this, FIVE_MINUTES);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        createNotificationChannel();

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        Notification notification = builder
                .setContentTitle("Smart Anti-Theft Pro")
                .setContentText("24/7 Lifetime Shield & 5-Min Auto GPS Active")
                .setSmallIcon(R.drawable.ic_vault_shield)
                .setOngoing(true)
                .build();

        startForeground(1, notification);
        AdminReceiver.applyEnterpriseLocks(this);

        locationHandler.removeCallbacks(autoLocationTask);
        locationHandler.post(autoLocationTask);

        powerGuardReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(intent.getAction())) {
                    String reason = intent.getStringExtra("reason");
                    if ("globalactions".equals(reason)) {
                        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
                        ComponentName admin = new ComponentName(context, AdminReceiver.class);
                        if (dpm != null && dpm.isAdminActive(admin)) {
                            dpm.lockNow();
                        }
                        fetchAndDispatchPinLocation("EMERGENCY: Power-Off Attempt Blocked!");
                    }
                }
            }
        };
        registerReceiver(powerGuardReceiver, new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
    }

    public void fetchAndDispatchPinLocation(String alertTitle) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .addOnSuccessListener(location -> {
                        if (location != null) {
                            String pinUrl = "https://maps.google.com/?q=" + location.getLatitude() + "," + location.getLongitude();
                            sendEmailNow(alertTitle, pinUrl);
                        } else {
                            fusedLocationClient.getLastLocation().addOnSuccessListener(lastLoc -> {
                                String fallback = lastLoc != null
                                        ? "https://maps.google.com/?q=" + lastLoc.getLatitude() + "," + lastLoc.getLongitude()
                                        : "GPS Acquiring Satellites (Ensure Location is ON)";
                                sendEmailNow(alertTitle, fallback);
                            });
                        }
                    });
        } else {
            sendEmailNow(alertTitle, "Location Permission Pending");
        }
    }

    private void sendEmailNow(String alertTitle, String pinUrl) {
        SharedPreferences prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        final String sender = prefs.getString("sender_gmail", "");
        final String appPass = prefs.getString("app_password", "");
        final String receiver = prefs.getString("receiver_gmail", "");

        if (sender.isEmpty() || receiver.isEmpty()) return;

        final String timeNow = new SimpleDateFormat("dd-MMM-yyyy hh:mm:ss a", Locale.getDefault()).format(new Date());

        new Thread(() -> {
            try {
                Properties props = new Properties();
                props.put("mail.smtp.auth", "true");
                props.put("mail.smtp.starttls.enable", "true");
                props.put("mail.smtp.host", "smtp.gmail.com");
                props.put("mail.smtp.port", "587");

                Session session = Session.getInstance(props, new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(sender, appPass);
                    }
                });

                Message message = new MimeMessage(session);
                message.setFrom(new InternetAddress(sender));
                message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(receiver));
                message.setSubject("Smart Anti-Theft Pro: " + alertTitle);
                message.setText(
                        "SMART ANTI-THEFT PRO — LIVE TELEMETRY\n" +
                        "Timestamp: " + timeNow + "\n" +
                        "Connected Device Gmail: " + sender + "\n\n" +
                        "Exact Map Pin (Tap to Navigate):\n" +
                        pinUrl + "\n\n" +
                        "Status: 24/7 Lifetime Hardware & EMI Shield ACTIVE"
                );
                Transport.send(message);
            } catch (Exception ignored) {}
        }).start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        locationHandler.removeCallbacks(autoLocationTask);
        if (powerGuardReceiver != null) {
            unregisterReceiver(powerGuardReceiver);
        }
        Intent restart = new Intent(getApplicationContext(), GuardService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(restart);
        } else {
            startService(restart);
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Anti-Theft Lifetime Guard", NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}
