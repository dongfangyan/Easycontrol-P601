package top.saymzx.easycontrol.app.adb;

import android.content.Context;
import android.net.DhcpInfo;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicBoolean;

// Wi-Fi 网关 IP 读取 + Android 11+ 无线调试 mDNS 自动发现（_adb-tls-connect._tcp / _adb-tls-pairing._tcp）
public final class WirelessDiscoveryHelper {
    public static final String SERVICE_CONNECT = "_adb-tls-connect._tcp.";
    public static final String SERVICE_PAIRING = "_adb-tls-pairing._tcp.";

    public interface DiscoveryCallback {
        void onFound(@NonNull String host, int port, boolean isPairing);
    }

    private final NsdManager nsdManager;
    private final WifiManager.MulticastLock multicastLock;
    private final AtomicBoolean stopped = new AtomicBoolean(false);
    private NsdManager.DiscoveryListener connectListener;
    private NsdManager.DiscoveryListener pairingListener;

    // 获取当前 Wi-Fi / 手机热点的网关 IP（热点模式下即手机本机地址，如 192.168.43.1）
    @Nullable
    public static String getWifiGatewayIp(@NonNull Context context) {
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return null;
            DhcpInfo dhcp = wm.getDhcpInfo();
            if (dhcp == null || dhcp.gateway == 0) return null;
            int g = dhcp.gateway;
            return (g & 0xFF) + "." + ((g >> 8) & 0xFF) + "." + ((g >> 16) & 0xFF) + "." + ((g >> 24) & 0xFF);
        } catch (Exception ignored) {
            return null;
        }
    }

    public WirelessDiscoveryHelper(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        nsdManager = (NsdManager) appCtx.getSystemService(Context.NSD_SERVICE);
        WifiManager wm = (WifiManager) appCtx.getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            multicastLock = wm.createMulticastLock("easycontrol_mdns");
            multicastLock.setReferenceCounted(false);
        } else {
            multicastLock = null;
        }
    }

    public void start(@NonNull DiscoveryCallback callback) {
        if (nsdManager == null || stopped.get()) return;
        try {
            if (multicastLock != null && !multicastLock.isHeld()) multicastLock.acquire();
        } catch (Exception ignored) {
        }
        connectListener = createListener(false, callback);
        pairingListener = createListener(true, callback);
        try {
            nsdManager.discoverServices(SERVICE_CONNECT, NsdManager.PROTOCOL_DNS_SD, connectListener);
        } catch (Exception ignored) {
        }
        try {
            nsdManager.discoverServices(SERVICE_PAIRING, NsdManager.PROTOCOL_DNS_SD, pairingListener);
        } catch (Exception ignored) {
        }
    }

    private NsdManager.DiscoveryListener createListener(boolean isPairing, DiscoveryCallback callback) {
        return new NsdManager.DiscoveryListener() {
            @Override
            public void onDiscoveryStarted(String regType) {
            }

            @Override
            public void onServiceFound(NsdServiceInfo serviceInfo) {
                if (stopped.get() || nsdManager == null) return;
                try {
                    nsdManager.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                        @Override
                        public void onResolveFailed(NsdServiceInfo info, int errorCode) {
                        }

                        @Override
                        public void onServiceResolved(NsdServiceInfo info) {
                            if (stopped.get()) return;
                            InetAddress host = info.getHost();
                            int port = info.getPort();
                            if (host == null || port <= 0) return;
                            // 优先使用 IPv4 地址
                            if (!(host instanceof Inet4Address) && host.getHostAddress() != null && host.getHostAddress().contains(":")) {
                                return;
                            }
                            String ip = host.getHostAddress();
                            if (ip != null && !ip.isEmpty()) {
                                callback.onFound(ip, port, isPairing);
                            }
                        }
                    });
                } catch (Exception ignored) {
                }
            }

            @Override
            public void onServiceLost(NsdServiceInfo serviceInfo) {
            }

            @Override
            public void onDiscoveryStopped(String serviceType) {
            }

            @Override
            public void onStartDiscoveryFailed(String serviceType, int errorCode) {
            }

            @Override
            public void onStopDiscoveryFailed(String serviceType, int errorCode) {
            }
        };
    }

    public void stop() {
        if (!stopped.compareAndSet(false, true)) return;
        if (nsdManager != null) {
            if (connectListener != null) {
                try {
                    nsdManager.stopServiceDiscovery(connectListener);
                } catch (Exception ignored) {
                }
            }
            if (pairingListener != null) {
                try {
                    nsdManager.stopServiceDiscovery(pairingListener);
                } catch (Exception ignored) {
                }
            }
        }
        try {
            if (multicastLock != null && multicastLock.isHeld()) multicastLock.release();
        } catch (Exception ignored) {
        }
    }
}
