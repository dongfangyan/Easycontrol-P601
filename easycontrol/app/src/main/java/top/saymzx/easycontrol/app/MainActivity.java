package top.saymzx.easycontrol.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.Pair;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import top.saymzx.easycontrol.app.adb.WirelessDiscoveryHelper;
import top.saymzx.easycontrol.app.adb.WirelessPairManager;
import top.saymzx.easycontrol.app.client.Client;
import top.saymzx.easycontrol.app.client.tools.AdbTools;
import top.saymzx.easycontrol.app.databinding.ActivityMainBinding;
import top.saymzx.easycontrol.app.databinding.ItemLoadingBinding;
import top.saymzx.easycontrol.app.entity.AppData;
import top.saymzx.easycontrol.app.entity.Device;
import top.saymzx.easycontrol.app.helper.DeviceListAdapter;
import top.saymzx.easycontrol.app.helper.MyBroadcastReceiver;
import top.saymzx.easycontrol.app.helper.ViewTools;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_CODE_PERMISSIONS = 100;

    private ActivityMainBinding activityMainBinding;
    public DeviceListAdapter deviceListAdapter;
    private static volatile boolean crashHandlerInstalled = false;
    private static final String CRASH_LOG_FILE = "last_crash.txt";
    // 广播
    private final MyBroadcastReceiver myBroadcastReceiver = new MyBroadcastReceiver();

    private void installCrashHandler() {
        if (crashHandlerInstalled) return;
        crashHandlerInstalled = true;
        final Thread.UncaughtExceptionHandler defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        final Context appCtx = getApplicationContext();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                File f = new File(appCtx.getFilesDir(), CRASH_LOG_FILE);
                try (FileOutputStream fos = new FileOutputStream(f)) {
                    fos.write(("Thread: " + t.getName() + "\n" + sw).getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
            if (defaultHandler != null) defaultHandler.uncaughtException(t, e);
        });
    }

    private void showLastCrashIfAny() {
        try {
            File f = new File(getApplicationContext().getFilesDir(), CRASH_LOG_FILE);
            if (!f.isFile() || f.length() == 0) return;
            byte[] buf = new byte[(int) Math.min(f.length(), 16384)];
            int read;
            try (FileInputStream fis = new FileInputStream(f)) {
                read = fis.read(buf);
            }
            // 读取后即删除，避免重复弹窗
            f.delete();
            if (read <= 0) return;
            String log = new String(buf, 0, read, StandardCharsets.UTF_8);
            new AlertDialog.Builder(this)
                    .setTitle("检测到上次闪退日志")
                    .setMessage(log)
                    .setPositiveButton("复制报错", (d, w) -> {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("crash", log));
                        Toast.makeText(this, "已复制闪退日志", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("关闭", null)
                    .show();
        } catch (Throwable ignored) {
        }
    }

    @SuppressLint("SourceLockedOrientationActivity")
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installCrashHandler();
        AppData.init(this);
        AppData.myBroadcastReceiver = myBroadcastReceiver;
        ViewTools.setStatusAndNavBar(this);
        ViewTools.setLocale(this);
        // 主动申请所需权限
        requestNecessaryPermissions();
        activityMainBinding = ActivityMainBinding.inflate(this.getLayoutInflater());
        setContentView(activityMainBinding.getRoot());
        // 设置设备列表适配器
        deviceListAdapter = new DeviceListAdapter(this);
        activityMainBinding.devicesList.setAdapter(deviceListAdapter);
        myBroadcastReceiver.setDeviceListAdapter(deviceListAdapter);
        // 设置按钮监听
        setButtonListener();
        // 注册广播监听
        myBroadcastReceiver.register(this);
        // 重置已连接设备
        try {
            myBroadcastReceiver.resetUSB();
        } catch (Throwable ignored) {
        }
        // 自启动设备 / 桌面快捷方式一键直达
        String shortcutUuid = getIntent() != null ? getIntent().getStringExtra("shortcut_uuid") : null;
        if (shortcutUuid != null && !shortcutUuid.isEmpty()) {
            AppData.uiHandler.postDelayed(() -> launchShortcutDevice(shortcutUuid), 300);
        } else {
            AppData.uiHandler.postDelayed(() -> {
                for (Device device : new ArrayList<>(AdbTools.devicesList))
                    if (device.connectOnStart) Client.startDevice(device);
            }, 2000);
        }
        // 若上次发生过闪退，弹窗展示具体堆栈便于排查（同时已移除上游 apk.kotlinx.com 联网查更新）
        AppData.uiHandler.post(this::showLastCrashIfAny);
    }

    // 主动申请运行时所需权限
    private void requestNecessaryPermissions() {
        // 1. 悬浮窗权限（SYSTEM_ALERT_WINDOW）——小窗/迷你模式必需
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        }
        // 2. 运行时权限：文件读取（Android 10以下）、通知（Android 13+）
        java.util.List<String> permissions = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!permissions.isEmpty()) {
            String[] permArray = new String[permissions.size()];
            permissions.toArray(permArray);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                requestPermissions(permArray, REQUEST_CODE_PERMISSIONS);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            for (int i = 0; i < grantResults.length; i++) {
                if (grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                    // 权限被拒绝，可在此提示用户
                }
            }
        }
    }

    @Override
    protected void onDestroy() {
        myBroadcastReceiver.unRegister(this);
        AppData.mainActivity = null;
        super.onDestroy();
    }

    // 设置按钮监听
    private void setButtonListener() {
        activityMainBinding.buttonAdd.setOnClickListener(v -> startActivity(new Intent(this, DeviceDetailActivity.class)));
        activityMainBinding.buttonSet.setOnClickListener(v -> startActivity(new Intent(this, SetActivity.class)));
        activityMainBinding.buttonWirelessPair.setOnClickListener(v -> showWirelessPairDialog());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String shortcutUuid = intent != null ? intent.getStringExtra("shortcut_uuid") : null;
        if (shortcutUuid != null && !shortcutUuid.isEmpty()) {
            launchShortcutDevice(shortcutUuid);
        }
    }

    private void launchShortcutDevice(String uuid) {
        Device target = null;
        for (Device d : AdbTools.devicesList) {
            if (uuid.equals(d.uuid)) {
                target = d;
                break;
            }
        }
        if (target == null && AppData.dbHelper != null) {
            target = AppData.dbHelper.getByUUID(uuid);
        }
        if (target != null) {
            Client.startDevice(target);
        } else {
            Toast.makeText(this, "未找到该快捷方式对应的设备配置", Toast.LENGTH_SHORT).show();
        }
    }

    // Android 11+ 无线调试配对并一键开启 5555 端口（支持 mDNS 自动扫描 + 热点网关填充 + 同步更新设备 IP）
    private void showWirelessPairDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_wireless_pair, null);
        EditText inputHost = dialogView.findViewById(R.id.input_pair_host);
        EditText inputPairPort = dialogView.findViewById(R.id.input_pair_port);
        EditText inputPairCode = dialogView.findViewById(R.id.input_pair_code);
        EditText inputConnectPort = dialogView.findViewById(R.id.input_connect_port);
        Button buttonMdnsScan = dialogView.findViewById(R.id.button_mdns_scan);
        Button buttonFillGateway = dialogView.findViewById(R.id.button_fill_gateway);
        TextView textScanStatus = dialogView.findViewById(R.id.text_scan_status);

        // 自动预填第一台网络设备的 IP
        for (Device d : AdbTools.devicesList) {
            if (d.isNetworkDevice() && d.address != null && !d.address.isEmpty()) {
                inputHost.setText(d.address.trim());
                break;
            }
        }

        final WirelessDiscoveryHelper[] discoveryHolder = new WirelessDiscoveryHelper[1];
        Runnable stopDiscovery = () -> {
            if (discoveryHolder[0] != null) {
                discoveryHolder[0].stop();
                discoveryHolder[0] = null;
            }
        };

        buttonFillGateway.setOnClickListener(v -> {
            String gw = WirelessDiscoveryHelper.getWifiGatewayIp(this);
            if (gw != null && !gw.isEmpty()) {
                inputHost.setText(gw);
                textScanStatus.setVisibility(View.VISIBLE);
                textScanStatus.setText("已填入当前 Wi-Fi/热点网关 IP：" + gw);
            } else {
                Toast.makeText(this, "未检测到有效 Wi-Fi 网关 IP", Toast.LENGTH_SHORT).show();
            }
        });

        buttonMdnsScan.setOnClickListener(v -> {
            stopDiscovery.run();
            textScanStatus.setVisibility(View.VISIBLE);
            textScanStatus.setText("正在局域网扫描手机「无线调试」端口...");
            WirelessDiscoveryHelper helper = new WirelessDiscoveryHelper(this);
            discoveryHolder[0] = helper;
            helper.start((foundHost, foundPort, isPairing) -> runOnUiThread(() -> {
                inputHost.setText(foundHost);
                if (isPairing) {
                    inputPairPort.setText(String.valueOf(foundPort));
                    textScanStatus.setText("已发现配对端口：" + foundHost + ":" + foundPort);
                } else {
                    inputConnectPort.setText(String.valueOf(foundPort));
                    textScanStatus.setText("已发现连接端口：" + foundHost + ":" + foundPort);
                }
            }));
            AppData.uiHandler.postDelayed(stopDiscovery, 15000);
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("无线配对并开启 5555")
                .setView(dialogView)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("配对并开启", null)
                .create();
        dialog.setOnDismissListener(d -> stopDiscovery.run());
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String host = inputHost.getText().toString().trim();
            String pairPortStr = inputPairPort.getText().toString().trim();
            String pairCode = inputPairCode.getText().toString().trim();
            String connectPortStr = inputConnectPort.getText().toString().trim();
            if (host.isEmpty() || connectPortStr.isEmpty()) {
                Toast.makeText(this, "请填写 IP 地址和无线调试连接端口", Toast.LENGTH_SHORT).show();
                return;
            }
            int pairPort = 0;
            int connectPort;
            try {
                if (!pairPortStr.isEmpty()) pairPort = Integer.parseInt(pairPortStr);
                connectPort = Integer.parseInt(connectPortStr);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "端口号格式不正确", Toast.LENGTH_SHORT).show();
                return;
            }
            if ((pairPort > 0) != !pairCode.isEmpty()) {
                Toast.makeText(this, "配对端口和 6 位配对码请同时填写或同时留空", Toast.LENGTH_SHORT).show();
                return;
            }
            final int finalPairPort = pairPort;
            stopDiscovery.run();
            dialog.dismiss();
            Pair<ItemLoadingBinding, Dialog> loading = ViewTools.createLoading(this);
            loading.first.text.setText("配对中...");
            loading.second.show();
            new Thread(() -> {
                String error = null;
                try {
                    WirelessPairManager.pairAndEnableTcpip5555(this, host, finalPairPort, pairCode, connectPort);
                } catch (Throwable e) {
                    error = e.getClass().getSimpleName() + ": " + (e.getMessage() != null ? e.getMessage() : e.toString());
                }
                final String finalError = error;
                AppData.uiHandler.post(() -> {
                    ViewTools.dismiss(loading.second);
                    if (finalError == null) {
                        onWireless5555Opened(host);
                    } else {
                        Toast.makeText(this, "失败：" + finalError, Toast.LENGTH_LONG).show();
                    }
                });
            }).start();
        }));
        dialog.show();
    }

    // 5555 开启成功后，若已有网络设备 IP 与当前 host 不一致，提示一键同步更新（切换家里 Wi-Fi / 热点超方便）
    private void onWireless5555Opened(String newHost) {
        List<Device> needUpdate = new ArrayList<>();
        for (Device d : AdbTools.devicesList) {
            if (d.isNetworkDevice() && !newHost.equals(d.address)) {
                needUpdate.add(d);
            }
        }
        if (needUpdate.isEmpty() || isFinishing() || isDestroyed()) {
            Toast.makeText(this, "已成功开启 " + newHost + ":5555，现在可直接点击设备连接", Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("已开启 " + newHost + ":5555")
                .setMessage("检测到列表中 " + needUpdate.size() + " 个网络设备的 IP 不是 " + newHost + "，是否一键同步更新为新 IP？")
                .setNegativeButton("暂不更新", null)
                .setPositiveButton("同步更新", (d, w) -> {
                    for (Device dev : needUpdate) {
                        dev.address = newHost;
                        AppData.dbHelper.update(dev);
                    }
                    if (deviceListAdapter != null) deviceListAdapter.update();
                    Toast.makeText(this, "已全部更新为 " + newHost, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (resultCode == RESULT_OK && requestCode == 1 && data != null) {
            Uri uri = data.getData();
            if (uri == null) {
                deviceListAdapter.pushFile(null, null);
            } else try {
                String fileName = "easycontrol_push_file";
                ContentResolver contentProvider = getContentResolver();
                InputStream inputStream = contentProvider.openInputStream(uri);
                //根据Uri查询文件名
                try {
                    try (Cursor cursor = contentProvider.query(uri, null, null, null, null)) {
                        if (cursor != null) {
                            cursor.moveToFirst();
                            int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                            fileName = cursor.getString(nameIndex);
                        }
                    }
                    deviceListAdapter.pushFile(inputStream, fileName);
                } catch (Exception e) {
                    if (inputStream != null) try {
                        inputStream.close();
                    } catch (Exception ignored) {
                    }
                    throw e;
                }
            } catch (Exception ignored) {
                deviceListAdapter.pushFile(null, null);
            }
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
    }
}