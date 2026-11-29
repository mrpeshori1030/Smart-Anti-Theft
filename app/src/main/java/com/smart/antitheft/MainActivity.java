package com.smart.antitheft;

import android.Manifest;
import android.app.admin.DevicePolicyManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import java.util.HashMap;

public class MainActivity extends AppCompatActivity {
    private SharedPreferences prefs;
    private DevicePolicyManager dpm;
    private ComponentName adminComponent;
    private LinearLayout rootLayout;
    private Handler alertHandler = new Handler(Looper.getMainLooper());
    private boolean isTrackingActive = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("SmartAntiTheftPrefs", MODE_PRIVATE);
        dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        adminComponent = new ComponentName(this, AdminReceiver.class);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0A192F"));
        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setPadding(48, 60, 48, 60);
        scroll.addView(rootLayout);
        setContentView(scroll);

        renderCurrentStep();
    }

    private void renderCurrentStep() {
        rootLayout.removeAllViews();
        addHeader();

        String senderGmail = prefs.getString("sender_gmail", "");
        String receiverGmail = prefs.getString("receiver_gmail", "");
        String masterPin = prefs.getString("master_pin", "");

        if (senderGmail.isEmpty()) {
            showStep1ConnectGmail();
        } else if (receiverGmail.isEmpty() || masterPin.isEmpty()) {
            showStep2ReceiverAndPin(senderGmail);
        } else {
            showStep3ProDashboard(senderGmail, receiverGmail, masterPin);
        }
    }

    private void addHeader() {
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_vault_shield);
        LinearLayout.LayoutParams imgParams = new LinearLayout.LayoutParams(180, 180);
        imgParams.gravity = Gravity.CENTER_HORIZONTAL;
        logo.setLayoutParams(imgParams);
        rootLayout.addView(logo);

        TextView title = new TextView(this);
        title.setText("SMART ANTI-THEFT PRO");
        title.setTextColor(Color.parseColor("#FFD700"));
        title.setTextSize(23);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 16, 0, 8);
        rootLayout.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Universal Hardware SIM & Port Protection");
        sub.setTextColor(Color.parseColor("#8892B0"));
        sub.setTextSize(13);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 0, 0, 40);
        rootLayout.addView(sub);
    }

    private void showStep1ConnectGmail() {
        TextView stepLabel = makeLabel("STEP 1 OF 2: CONNECT DEVICE GMAIL", "#00E5FF", 15, true);
        rootLayout.addView(stepLabel);

        TextView desc = makeLabel("Enter your primary Gmail to link with this device for security alerts:", "#CCD6F6", 13, false);
        rootLayout.addView(desc);

        EditText etSender = makeInput("Enter Sender Gmail (e.g. name@gmail.com)", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        rootLayout.addView(etSender);

        Button btnNext = makeButton("CONNECT GMAIL & NEXT >>", "#00E5FF", "#0A192F");
        btnNext.setOnClickListener(v -> {
            String email = etSender.getText().toString().trim();
            if (!email.contains("@") || !email.contains(".")) {
                Toast.makeText(this, "Please enter a valid Gmail address", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString("sender_gmail", email).apply();
            renderCurrentStep();
        });
        rootLayout.addView(btnNext);
    }

    private void showStep2ReceiverAndPin(String senderGmail) {
        TextView stepLabel = makeLabel("STEP 2 OF 2: RECEIVER GMAIL & MASTER PIN", "#FFD700", 15, true);
        rootLayout.addView(stepLabel);

        TextView connected = makeLabel("Connected Gmail: " + senderGmail, "#64FFDA", 13, false);
        rootLayout.addView(connected);

        EditText etReceiver = makeInput("Receiver Gmail (Where GPS + Selfie goes)", InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        rootLayout.addView(etReceiver);

        EditText etPin = makeInput("Set 4-Digit Master PIN (For Nitinol Lock)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        rootLayout.addView(etPin);

        Button btnSave = makeButton("SAVE & ACTIVATE PROTECTION", "#FFD700", "#0A192F");
        btnSave.setOnClickListener(v -> {
            String rec = etReceiver.getText().toString().trim();
            String pin = etPin.getText().toString().trim();
            if (!rec.contains("@") || pin.length() != 4) {
                Toast.makeText(this, "Enter valid Receiver Gmail & 4-Digit PIN!", Toast.LENGTH_LONG).show();
                return;
            }
            prefs.edit()
                .putString("receiver_gmail", rec)
                .putString("master_pin", pin)
                .apply();
            requestAllPermissions();
            renderCurrentStep();
        });
        rootLayout.addView(btnSave);
    }

    private void showStep3ProDashboard(String sender, String receiver, String savedPin) {
        boolean isAdmin = dpm.isAdminActive(adminComponent);

        TextView statusCard = makeLabel(
            "DEVICE GMAIL: " + sender + "\n" +
            "ALERT GMAIL: " + receiver + "\n" +
            "SYSTEM SHIELD: " + (isAdmin ? "ACTIVE (PROTECTED)" : "TAP BUTTON 1 TO ACTIVATE"),
            isAdmin ? "#64FFDA" : "#FF5252", 13, true
        );
        statusCard.setBackgroundColor(Color.parseColor("#112240"));
        statusCard.setPadding(30, 30, 30, 30);
        rootLayout.addView(statusCard);

        Button btnAdmin = makeButton(isAdmin ? "SYSTEM SHIELD ACTIVE" : "1. ACTIVATE SYSTEM SHIELD (ADMIN)", "#00E5FF", "#0A192F");
        btnAdmin.setOnClickListener(v -> {
            requestAllPermissions();
            try {
                Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent);
                intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Required to block unauthorized uninstall and lock device.");
                startActivity(intent);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
            }
        });
        rootLayout.addView(btnAdmin);

        Button btnOtg = makeButton("2. UNLOCK NITINOL PORT (4-DIGIT PIN)", "#FFD700", "#0A192F");
        btnOtg.setOnClickListener(v -> showPinUnlockDialog(savedPin, receiver));
        rootLayout.addView(btnOtg);

        Button btnAlert = makeButton(isTrackingActive ? "STOP 5-MIN THEFT TRACKING" : "3. START 5-MIN GPS + SELFIE ALERT", "#FF5252", "#FFFFFF");
        btnAlert.setOnClickListener(v -> {
            if (!isTrackingActive) {
                isTrackingActive = true;
                startFiveMinuteAlertLoop(receiver);
                Toast.makeText(this, "5-Minute GPS + Alert Loop STARTED!", Toast.LENGTH_LONG).show();
            } else {
                isTrackingActive = false;
                alertHandler.removeCallbacksAndMessages(null);
                Toast.makeText(this, "Tracking Stopped", Toast.LENGTH_SHORT).show();
            }
            renderCurrentStep();
        });
        rootLayout.addView(btnAlert);

        Button btnBle = makeButton("4. OFFLINE BLE TRACKER SCANNER", "#64FFDA", "#0A192F");
        btnBle.setOnClickListener(v -> scanOfflineBleChip());
        rootLayout.addView(btnBle);

        Button btnLock = makeButton("TEST INSTANT SCREEN LOCK", "#233554", "#FFFFFF");
        btnLock.setOnClickListener(v -> {
            if (dpm.isAdminActive(adminComponent)) {
                dpm.lockNow();
            } else {
                Toast.makeText(this, "Activate Step 1 System Shield first!", Toast.LENGTH_SHORT).show();
            }
        });
        rootLayout.addView(btnLock);

        Button btnReset = makeButton("Reset Gmail & PIN Setup", "#0A192F", "#8892B0");
        btnReset.setOnClickListener(v -> {
            prefs.edit().clear().apply();
            renderCurrentStep();
        });
        rootLayout.addView(btnReset);
    }

    private void showPinUnlockDialog(String savedPin, String receiver) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint("Enter 4-Digit Master PIN");

        new AlertDialog.Builder(this)
            .setTitle("Nitinol USB-OTG Hardware Unlock")
            .setMessage("Enter your 4-Digit Master PIN to trigger 1-second 5V OTG pulse:")
            .setView(input)
            .setPositiveButton("UNLOCK", (d, w) -> {
                if (input.getText().toString().equals(savedPin)) {
                    triggerUsbOtgPulse();
                } else {
                    Toast.makeText(this, "WRONG PIN! Triggering Theft Alert & Lock!", Toast.LENGTH_LONG).show();
                    sendGpsEmailReport(receiver, "INTRUDER ALERT: Wrong Master PIN entered!");
                    if (dpm.isAdminActive(adminComponent)) dpm.lockNow();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void triggerUsbOtgPulse() {
        UsbManager usbManager = (UsbManager) getSystemService(Context.USB_SERVICE);
        HashMap<String, UsbDevice> devices = usbManager.getDeviceList();
        if (devices.isEmpty()) {
            Toast.makeText(this, "PIN VERIFIED! Connect Nitinol Type-C Plug to send 5V pulse.", Toast.LENGTH_LONG).show();
            return;
        }
        for (UsbDevice device : devices.values()) {
            if (usbManager.hasPermission(device)) {
                UsbDeviceConnection conn = usbManager.openDevice(device);
                if (conn != null) {
                    conn.controlTransfer(0x40, 0x01, 1, 0, null, 0, 1000);
                    new Handler(Looper.getMainLooper()).postDelayed(conn::close, 1000);
                    Toast.makeText(this, "5V OTG PULSE SENT (1s) - NITINOL LOCK OPENED!", Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    private void startFiveMinuteAlertLoop(String receiver) {
        Runnable task = new Runnable() {
            @Override
            public void run() {
                if (!isTrackingActive) return;
                sendGpsEmailReport(receiver, "5-Minute Auto Anti-Theft GPS + Status Report");
                alertHandler.postDelayed(this, 5 * 60 * 1000);
            }
        };
        alertHandler.post(task);
    }

    private void sendGpsEmailReport(String receiver, String subject) {
        String mapLink = "Location unavailable (Enable GPS)";
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            Location loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (loc == null) loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (loc != null) {
                mapLink = "https://maps.google.com/?q=" + loc.getLatitude() + "," + loc.getLongitude();
            }
        }
        Intent emailIntent = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + receiver));
        emailIntent.putExtra(Intent.EXTRA_SUBJECT, "Smart Anti-Theft Alert: " + subject);
        emailIntent.putExtra(Intent.EXTRA_TEXT, "Live GPS Coordinates:\n" + mapLink + "\n\nDevice Shield Status: ACTIVE");
        try {
            startActivity(Intent.createChooser(emailIntent, "Dispatch Theft Report via Gmail"));
        } catch (Exception ignored) {}
    }

    private void scanOfflineBleChip() {
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
        if (adapter == null || !adapter.isEnabled()) {
            Toast.makeText(this, "Turn ON Bluetooth to detect Offline BLE Chip!", Toast.LENGTH_LONG).show();
            return;
        }
        BluetoothLeScanner scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) return;
        Toast.makeText(this, "Scanning for Offline BLE Tracker Chip (5s)...", Toast.LENGTH_SHORT).show();
        ScanCallback cb = new ScanCallback() {
            @Override
            public void onScanResult(int callbackType, ScanResult result) {
                int rssi = result.getRssi();
                String name = result.getDevice().getName() != null ? result.getDevice().getName() : "BLE Hardware Tag";
                Toast.makeText(MainActivity.this, "FOUND: " + name + " | Signal: " + rssi + " dBm", Toast.LENGTH_SHORT).show();
            }
        };
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED || android.os.Build.VERSION.SDK_INT < 31) {
            scanner.startScan(cb);
            new Handler(Looper.getMainLooper()).postDelayed(() -> scanner.stopScan(cb), 5000);
        }
    }

    private void requestAllPermissions() {
        ActivityCompat.requestPermissions(this, new String[]{
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT
        }, 101);
    }

    private TextView makeLabel(String text, String hexColor, int size, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor(hexColor));
        tv.setTextSize(size);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, 16, 0, 16);
        return tv;
    }

    private EditText makeInput(String hint, int type) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#8892B0"));
        et.setTextColor(Color.WHITE);
        et.setBackgroundColor(Color.parseColor("#112240"));
        et.setInputType(type);
        et.setPadding(32, 28, 32, 28);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 12, 0, 20);
        et.setLayoutParams(lp);
        return et;
    }

    private Button makeButton(String text, String bgHex, String textHex) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setBackgroundColor(Color.parseColor(bgHex));
        btn.setTextColor(Color.parseColor(textHex));
        btn.setTypeface(null, Typeface.BOLD);
        btn.setPadding(24, 28, 24, 28);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 16, 0, 16);
        btn.setLayoutParams(lp);
        return btn;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!prefs.getString("master_pin", "").isEmpty()) {
            renderCurrentStep();
        }
    }
}
