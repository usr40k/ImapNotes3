package de.niendo.ImapNotes3.Miscs;

import android.content.Context;
import android.util.Log;

import org.conscrypt.Conscrypt;

import java.io.InputStream;
import java.security.KeyStore;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import de.niendo.ImapNotes3.R;

/**
 * Old Android versions lack TLS 1.3, ship with TLS 1.2 switched off and have an outdated
 * certificate store. Conscrypt supplies the protocols, res/raw/cacerts.pem the Mozilla roots.
 */
public final class Tls {
    private static final String TAG = "IN_Tls";
    private static TrustManager[] trustManagers;

    private Tls() {
    }

    public static synchronized void install(Context context) {
        Security.insertProviderAt(Conscrypt.newProvider(), 1);
        try (InputStream in = context.getResources().openRawResource(R.raw.cacerts)) {
            KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
            store.load(null, null);
            int i = 0;
            for (Certificate cert : CertificateFactory.getInstance("X.509").generateCertificates(in)) {
                store.setCertificateEntry("mozilla" + i++, cert);
            }
            trustManagers = new TrustManager[]{either(manager(null), manager(store))};
        } catch (Exception e) {
            Log.e(TAG, "Loading bundled certificates failed", e);
        }
    }

    /** Null if the bundled certificates could not be loaded. */
    public static synchronized TrustManager[] trustManagers() {
        return trustManagers;
    }

    private static X509TrustManager manager(KeyStore store) throws Exception {
        TrustManagerFactory factory =
                TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(store);
        return (X509TrustManager) factory.getTrustManagers()[0];
    }

    /** Accepts a chain that the system store (including user-added CAs) or the bundle accepts. */
    private static X509TrustManager either(X509TrustManager system, X509TrustManager bundled) {
        return new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                system.checkClientTrusted(chain, authType);
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                try {
                    system.checkServerTrusted(chain, authType);
                } catch (CertificateException e) {
                    bundled.checkServerTrusted(chain, authType);
                }
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return bundled.getAcceptedIssuers();
            }
        };
    }
}
