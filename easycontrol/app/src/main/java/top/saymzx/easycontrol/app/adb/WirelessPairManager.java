package top.saymzx.easycontrol.app.adb;

import android.content.Context;
import android.os.Build;
import android.sun.security.x509.AlgorithmId;
import android.sun.security.x509.CertificateAlgorithmId;
import android.sun.security.x509.CertificateExtensions;
import android.sun.security.x509.CertificateIssuerName;
import android.sun.security.x509.CertificateSerialNumber;
import android.sun.security.x509.CertificateSubjectName;
import android.sun.security.x509.CertificateValidity;
import android.sun.security.x509.CertificateVersion;
import android.sun.security.x509.CertificateX509Key;
import android.sun.security.x509.KeyIdentifier;
import android.sun.security.x509.PrivateKeyUsageExtension;
import android.sun.security.x509.SubjectKeyIdentifierExtension;
import android.sun.security.x509.X500Name;
import android.sun.security.x509.X509CertImpl;
import android.sun.security.x509.X509CertInfo;

import androidx.annotation.NonNull;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Date;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbStream;

// Android 11+ 无线调试配对管理器（基于 libadb-android + Conscrypt 实现 SPAKE2 + TLSv1.3）
// 用途：免电脑直接在 P601 上完成配对，并向被控端发送 tcpip:5555 开启经典 ADB 端口
public class WirelessPairManager extends AbsAdbConnectionManager {
    private static final String KEY_FILE = "wireless_adb_key.der";
    private static final String CERT_FILE = "wireless_adb_cert.der";
    private static WirelessPairManager INSTANCE;

    private final byte[] privateKeyBytes;
    private final byte[] certBytes;

    public static synchronized WirelessPairManager getInstance(@NonNull Context context) throws Exception {
        if (INSTANCE == null) {
            INSTANCE = new WirelessPairManager(context.getApplicationContext());
        }
        return INSTANCE;
    }

    private WirelessPairManager(@NonNull Context context) throws Exception {
        // 声明目标 adbd API 为 Android 13，确保在 Android 10 平板上也能走 TLSv1.3 配对/连接流程
        setApi(Build.VERSION_CODES.TIRAMISU);
        setTimeout(10, TimeUnit.SECONDS);

        File keyFile = new File(context.getFilesDir(), KEY_FILE);
        File certFile = new File(context.getFilesDir(), CERT_FILE);
        if (keyFile.exists() && certFile.exists()) {
            privateKeyBytes = readAllBytes(keyFile);
            certBytes = readAllBytes(certFile);
        } else {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
            keyPairGenerator.initialize(2048, SecureRandom.getInstance("SHA1PRNG"));
            KeyPair keyPair = keyPairGenerator.generateKeyPair();
            PublicKey publicKey = keyPair.getPublic();
            PrivateKey privateKey = keyPair.getPrivate();

            String subject = "CN=Easycontrol-P601";
            String algorithmName = "SHA512withRSA";
            long now = System.currentTimeMillis();
            long expiry = now + 10L * 365 * 24 * 60 * 60 * 1000L; // 10 年有效期
            Date notBefore = new Date(now);
            Date notAfter = new Date(expiry);

            CertificateExtensions extensions = new CertificateExtensions();
            extensions.set("SubjectKeyIdentifier", new SubjectKeyIdentifierExtension(
                    new KeyIdentifier(publicKey).getIdentifier()));
            extensions.set("PrivateKeyUsage", new PrivateKeyUsageExtension(notBefore, notAfter));

            X500Name x500Name = new X500Name(subject);
            X509CertInfo info = new X509CertInfo();
            info.set("version", new CertificateVersion(2));
            info.set("serialNumber", new CertificateSerialNumber(new Random().nextInt() & Integer.MAX_VALUE));
            info.set("algorithmID", new CertificateAlgorithmId(AlgorithmId.get(algorithmName)));
            info.set("subject", new CertificateSubjectName(x500Name));
            info.set("key", new CertificateX509Key(publicKey));
            info.set("validity", new CertificateValidity(notBefore, notAfter));
            info.set("issuer", new CertificateIssuerName(x500Name));
            info.set("extensions", extensions);

            X509CertImpl cert = new X509CertImpl(info);
            cert.sign(privateKey, algorithmName);

            privateKeyBytes = privateKey.getEncoded();
            certBytes = cert.getEncoded();
            writeAllBytes(keyFile, privateKeyBytes);
            writeAllBytes(certFile, certBytes);
        }
    }

    // 每次返回新实例，避免 libadb 在 pair() 结束后调用 destroy() 销毁缓存私钥
    @NonNull
    @Override
    protected PrivateKey getPrivateKey() {
        try {
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(privateKeyBytes));
        } catch (Exception e) {
            throw new RuntimeException("加载无线配对私钥失败", e);
        }
    }

    @NonNull
    @Override
    protected Certificate getCertificate() {
        try {
            return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(certBytes));
        } catch (Exception e) {
            throw new RuntimeException("加载无线配对证书失败", e);
        }
    }

    @NonNull
    @Override
    protected String getDeviceName() {
        return "Easycontrol-P601";
    }

    private static byte[] readAllBytes(File file) throws Exception {
        byte[] buf = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            int offset = 0;
            while (offset < buf.length) {
                int r = fis.read(buf, offset, buf.length - offset);
                if (r == -1) break;
                offset += r;
            }
        }
        return buf;
    }

    private static void writeAllBytes(File file, byte[] data) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(data);
        }
    }

    // 执行无线配对（可选）并连接目标设备开启 tcpip:5555
    public static void pairAndEnableTcpip5555(
            @NonNull Context context,
            @NonNull String host,
            int pairPort,
            String pairingCode,
            int connectPort
    ) throws Exception {
        WirelessPairManager manager = getInstance(context);
        try {
            manager.disconnect();
        } catch (Exception ignored) {
        }
        if (pairPort > 0 && pairingCode != null && !pairingCode.isEmpty()) {
            boolean paired = manager.pair(host, pairPort, pairingCode);
            if (!paired) {
                throw new Exception("配对失败，请确认配对端口和 6 位配对码是否正确且弹窗未关闭");
            }
        }
        boolean connected = manager.connect(host, connectPort);
        if (!connected) {
            throw new Exception("连接无线调试端口失败，请确认连接端口是否正确且已配对");
        }
        try (AdbStream stream = manager.openStream("tcpip:5555")) {
            InputStream is = stream.openInputStream();
            byte[] buf = new byte[256];
            try {
                is.read(buf);
            } catch (Exception ignored) {
            }
        } finally {
            try {
                manager.disconnect();
            } catch (Exception ignored) {
            }
        }
    }
}
