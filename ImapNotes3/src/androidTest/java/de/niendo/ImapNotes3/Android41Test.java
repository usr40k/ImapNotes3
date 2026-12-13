package de.niendo.ImapNotes3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;

import de.niendo.ImapNotes3.Miscs.Tls;
import jp.wasabeef.richeditor.RichEditor;

@RunWith(AndroidJUnit4.class)
public class Android41Test {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Activity activity;

    @Before
    public void start() {
        Intent intent = new Intent(instrumentation.getTargetContext(), ListActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity = instrumentation.startActivitySync(intent);
    }

    @After
    public void stop() {
        activity.finish();
    }

    @Test
    public void appStarts() throws Exception {
        Thread.sleep(3000);
        assertNotNull(activity.getWindow().getDecorView());
    }

    @Test
    public void editorRoundTripsText() throws Exception {
        String text = "<div>100% it's \"quoted\" a+b &amp; #1? ü€</div>";
        CountDownLatch loaded = new CountDownLatch(1);
        CountDownLatch received = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>();
        AtomicReference<RichEditor> editor = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            RichEditor view = new RichEditor(activity);
            view.setOnInitialLoadListener(ready -> loaded.countDown());
            activity.addContentView(view, new android.view.ViewGroup.LayoutParams(-1, -1));
            editor.set(view);
        });
        assertTrue("editor did not load", loaded.await(30, TimeUnit.SECONDS));
        instrumentation.runOnMainSync(() -> {
            editor.get().setHtml(text);
            editor.get().setOnJSDataListener(value -> {
                result.set(value);
                received.countDown();
            });
            editor.get().getHtml();
        });
        assertTrue("no data from editor", received.await(30, TimeUnit.SECONDS));
        assertEquals(text, result.get());
    }

    @Test
    public void connectsToModernTlsServers() throws Exception {
        handshake("valid-isrgrootx1.letsencrypt.org", 443);
        handshake("imap.gmail.com", 993);
    }

    private void handshake(String host, int port) throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, Tls.trustManagers(), null);
        try (SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket(host, port)) {
            socket.setSoTimeout(30000);
            socket.startHandshake();
        }
    }
}
