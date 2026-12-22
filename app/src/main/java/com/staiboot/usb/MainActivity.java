package com.staiboot.usb;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.hardware.usb.*;
import android.provider.OpenableColumns;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private static final int PICK = 10;
    private static final String PERMISSION = "com.staiboot.usb.PERMISSION";

    private UsbManager usb;
    private LinearLayout root;
    private TextView imageLabel, deviceLabel, status;
    private Button pick, scan, write;
    private ProgressBar bar;
    private Uri image;
    private long size = -1;
    private String imageName = "";
    private UsbDevice selected;
    private boolean busy;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (PERMISSION.equals(action)) {
                if (selected != null && usb.hasPermission(selected)) {
                    confirm();
                } else {
                    setStatus("USB permission was not granted.");
                }
            } else if (UsbManager.ACTION_USB_DEVICE_DETACHED.equals(action)) {
                UsbDevice detached = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
                if (selected != null && detached != null
                        && selected.getDeviceId() == detached.getDeviceId()) {
                    if (!busy) selected = null;
                    deviceLabel.setText(busy
                            ? "USB disconnected — current operation may fail"
                            : "USB disconnected");
                    refresh();
                }
            }
        }
    };

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private TextView label(String value, int sizeSp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        view.setPadding(0, dp(5), 0, dp(5));
        return view;
    }

    private Button makeButton(String value, int color) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(15);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setMinHeight(dp(50));
        button.setBackground(rounded(color, 15));
        return button;
    }

    private void addToRoot(View view) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(15);
        root.addView(view, params);
    }

    private LinearLayout panel(String heading, String hint) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(17), dp(15), dp(17), dp(17));
        box.setBackground(rounded(0xff24243e, 18));

        TextView title = label(heading, 14, 0xff38e6b0);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        box.addView(title);

        if (hint != null && !hint.isEmpty()) {
            TextView subtitle = label(hint, 12, 0xffa8a9c5);
            box.addView(subtitle);
        }
        addToRoot(box);
        return box;
    }

    private void addToPanel(LinearLayout panel, View view) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(10);
        panel.addView(view, params);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        usb = (UsbManager) getSystemService(USB_SERVICE);

        getWindow().setStatusBarColor(0xff15152d);
        getWindow().setNavigationBarColor(0xff15152d);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xff15152d);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(20));
        scroll.addView(root);
        setContentView(scroll);

        // Respect system bars on Android versions that enforce edge-to-edge.
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            int top;
            int bottom;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars =
                        insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            root.setPadding(dp(20), top + dp(18), dp(20), bottom + dp(18));
            return view.onApplyWindowInsets(insets);
        });

        TextView brand = label("ST  /  USB BOOT", 28, 0xff38e6b0);
        brand.setTypeface(null, android.graphics.Typeface.BOLD);
        addToRoot(brand);
        addToRoot(label("A simple USB image writer", 15, 0xffb5a5ff));
        addToRoot(label("SELECT  •  CONNECT  •  WRITE  •  VERIFY", 11, 0xffa8a9c5));

        LinearLayout imagePanel = panel("01  /  IMAGE SOURCE",
                "Choose a raw disk image from your phone");
        imageLabel = label("No image selected", 14, 0xffeeeeff);
        addToPanel(imagePanel, imageLabel);
        pick = makeButton("Choose ISO / IMG", 0xff7655f5);
        addToPanel(imagePanel, pick);

        LinearLayout usbPanel = panel("02  /  USB TARGET",
                "Connect a USB flash drive using a compatible OTG adapter");
        deviceLabel = label("No USB drive selected", 14, 0xffeeeeff);
        addToPanel(usbPanel, deviceLabel);
        scan = makeButton("Scan USB devices", 0xff7655f5);
        addToPanel(usbPanel, scan);

        LinearLayout writePanel = panel("03  /  WRITE & VERIFY",
                "The selected drive will be overwritten");
        TextView warning = label(
                "WARNING  •  All existing files on the selected USB drive will be erased. " +
                "Use a spare drive and do not disconnect it during writing.",
                13, 0xffffbf69);
        addToPanel(writePanel, warning);

        bar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        addToPanel(writePanel, bar);

        status = label("Ready — select an ISO or IMG file.", 13, 0xffb5a5ff);
        addToPanel(writePanel, status);

        write = makeButton("Write image & verify", 0xff16866c);
        addToPanel(writePanel, write);

        addToRoot(label(
                "Supports compatible USB mass-storage drives and raw / hybrid images. " +
                "Not every ISO is bootable when written directly.",
                11, 0xff8585a5));

        pick.setOnClickListener(v -> chooseImage());
        scan.setOnClickListener(v -> scanDevices());
        write.setOnClickListener(v -> requestUsbPermission());

        IntentFilter filter = new IntentFilter(PERMISSION);
        filter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(receiver, filter);
        }

        if (state != null) {
            image = state.getParcelable("image");
            if (image != null) describeImage(image);
        }
        refresh();
    }

    private void chooseImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, PICK);
    }

    private void refresh() {
        if (pick == null || scan == null || write == null) return;
        pick.setEnabled(!busy);
        scan.setEnabled(!busy);
        boolean connected = selected != null
                && usb.getDeviceList().containsKey(selected.getDeviceName());
        write.setEnabled(!busy && image != null && size > 0 && connected);
        write.setAlpha(write.isEnabled() ? 1f : 0.55f);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (image != null) out.putParcelable("image", image);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode,
                                               Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            Uri chosen = data.getData();
            try {
                int flags = data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                if (flags != 0) getContentResolver()
                        .takePersistableUriPermission(chosen, flags);
            } catch (SecurityException ignored) {
                // The selected file remains readable for the current activity session.
            }
            if (describeImage(chosen)) {
                image = chosen;
            } else {
                image = null;
                size = -1;
            }
            refresh();
        }
    }

    private boolean describeImage(Uri uri) {
        size = -1;
        imageName = "Image";
        int sizeColumn = -1;
        int nameColumn = -1;

        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameColumn >= 0 && !cursor.isNull(nameColumn)) {
                    imageName = cursor.getString(nameColumn);
                }
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                    size = cursor.getLong(sizeColumn);
                }
            }
        } catch (Exception ignored) { }

        String lower = imageName.toLowerCase(Locale.ROOT);
        boolean supported = lower.endsWith(".iso") || lower.endsWith(".img")
                || lower.endsWith(".raw") || lower.endsWith(".bin");
        if (!supported) {
            imageLabel.setText("Unsupported file — choose .iso, .img, .raw or .bin");
            setStatus("Only raw disk-image files are accepted.");
            return false;
        }

        if (size <= 0) {
            try (android.content.res.AssetFileDescriptor afd =
                         getContentResolver().openAssetFileDescriptor(uri, "r")) {
                if (afd != null) size = afd.getLength();
            } catch (Exception ignored) { }
        }

        imageLabel.setText(imageName + "  •  "
                + (size > 0
                ? String.format(Locale.US, "%.1f MB", size / 1048576.0)
                : "Unknown size"));
        if (size <= 0) {
            setStatus("The selected file size could not be determined.");
            return false;
        }
        setStatus("Image ready. Select a USB drive.");
        return true;
    }

    private boolean isMassStorage(UsbDevice device) {
        for (int i = 0; i < device.getInterfaceCount(); i++) {
            UsbInterface usbInterface = device.getInterface(i);
            if (usbInterface.getInterfaceClass() == 8
                    && usbInterface.getInterfaceSubclass() == 6
                    && usbInterface.getInterfaceProtocol() == 0x50) {
                return true;
            }
        }
        return false;
    }

    private String deviceName(UsbDevice device) {
        return "USB  " + String.format(Locale.US, "%04X:%04X",
                device.getVendorId(), device.getProductId())
                + "  •  " + device.getDeviceName();
    }

    private void scanDevices() {
        ArrayList<UsbDevice> devices = new ArrayList<>();
        for (UsbDevice device : usb.getDeviceList().values()) {
            if (isMassStorage(device)) devices.add(device);
        }
        selected = null;
        refresh();

        if (devices.isEmpty()) {
            deviceLabel.setText("No compatible USB storage found. Check the OTG adapter.");
            setStatus("Connect a USB mass-storage flash drive and scan again.");
            return;
        }

        String[] names = new String[devices.size()];
        for (int i = 0; i < devices.size(); i++) {
            names[i] = deviceName(devices.get(i));
        }

        new AlertDialog.Builder(this)
                .setTitle("Select USB drive")
                .setItems(names, (dialog, which) -> {
                    selected = devices.get(which);
                    deviceLabel.setText(deviceName(selected));
                    setStatus("USB selected. Confirm the drive before writing.");
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void requestUsbPermission() {
        if (selected == null || image == null || busy) return;

        if (!usb.getDeviceList().containsKey(selected.getDeviceName())) {
            selected = null;
            deviceLabel.setText("USB disconnected");
            setStatus("Reconnect the USB drive.");
            refresh();
            return;
        }

        if (usb.hasPermission(selected)) {
            confirmDestructiveWrite();
            return;
        }

        Intent intent = new Intent(PERMISSION).setPackage(getPackageName());
        PendingIntent pending = PendingIntent.getBroadcast(this,
                selected.getDeviceId(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        usb.requestPermission(selected, pending);
        setStatus("Waiting for USB permission…");
    }

    private void confirmDestructiveWrite() {
        if (selected == null || image == null || busy) return;

        new AlertDialog.Builder(this)
                .setTitle("Erase and write USB drive?")
                .setMessage("This will overwrite the selected drive and erase existing data.\n\n"
                        + deviceName(selected) + "\n"
                        + "Image: " + imageName + "\n"
                        + "Size: " + String.format(Locale.US, "%.1f MB",
                        size / 1048576.0)
                        + "\n\nBack up important files first. Eject the drive in Android "
                        + "before proceeding if it is mounted.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Erase and write",
                        (dialog, which) -> startWrite())
                .show();
    }

    private void setStatus(String message) {
        if (status != null) status.setText(message);
    }

    private void startWrite() {
        final UsbDevice target = selected;
        final Uri source = image;
        final long imageSize = size;

        if (target == null || source == null || imageSize <= 0) return;
        if (!usb.hasPermission(target)) {
            setStatus("USB permission expired. Scan the drive and try again.");
            refresh();
            return;
        }

        busy = true;
        bar.setProgress(0);
        setStatus("Opening USB drive…");
        refresh();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        Thread worker = new Thread(() -> {
            String result;
            try (UsbWriter writer = new UsbWriter(usb, target)) {
                writer.write(getContentResolver(), source, imageSize,
                        (percent, phase) -> runOnUiThread(() -> {
                            if (!isFinishing() && !isDestroyed()) {
                                bar.setProgress(percent);
                                setStatus(phase + "  •  " + percent + "%");
                            }
                        }));
                result = "Completed and verified. Safely eject the USB drive.";
            } catch (Exception error) {
                String reason = error.getMessage();
                result = "Failed: " + (reason == null ? "unknown USB error" : reason)
                        + ". The drive may be incomplete.";
            }

            final String message = result;
            runOnUiThread(() -> {
                busy = false;
                setStatus(message);
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                refresh();
            });
        }, "ST-USB-Writer");
        worker.start();
    }

    @Override public void onBackPressed() {
        if (busy) {
            new AlertDialog.Builder(this)
                    .setTitle("Writing in progress")
                    .setMessage("Do not disconnect the USB drive. Leaving now may interrupt writing.")
                    .setPositiveButton("Stay here", null)
                    .setNegativeButton("Leave anyway", (dialog, which) -> super.onBackPressed())
                    .show();
        } else {
            super.onBackPressed();
        }
    }

    @Override protected void onDestroy() {
        try {
            unregisterReceiver(receiver);
        } catch (IllegalArgumentException ignored) { }
        super.onDestroy();
    }
}
