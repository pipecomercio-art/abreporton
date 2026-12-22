package cl.abreporton;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.hardware.biometrics.BiometricManager.Authenticators;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.view.Gravity;
import android.widget.TextView;

/** Pide huella o PIN, envía una sola orden y muestra el resultado. */
public class OpenActivity extends Activity {
    private final CancellationSignal cancel = new CancellationSignal();
    private int id;
    private GateConfig gate;
    private TextView text;
    private boolean sent;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        gate = Store.load(this, id);
        if (gate == null) { GateWidget.idle(this, id); finish(); return; }
        text = new TextView(this);
        text.setTextSize(20);
        text.setGravity(Gravity.CENTER);
        int p = (int) (32 * getResources().getDisplayMetrics().density);
        text.setPadding(p, p, p, p);
        text.setText(gate.name);
        setContentView(text);

        new BiometricPrompt.Builder(this)
                .setTitle("Abrir " + gate.name)
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK | Authenticators.DEVICE_CREDENTIAL)
                .build()
                .authenticate(cancel, getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { send(); }
                    @Override public void onAuthenticationError(int code, CharSequence msg) {
                        if (code == BiometricPrompt.BIOMETRIC_ERROR_NO_DEVICE_CREDENTIAL)
                            finishWith("Activa un PIN o huella en el teléfono", R.drawable.bg_fail);
                        else finish();
                    }
                });
    }

    private void send() {
        if (sent || isDestroyed()) return;
        sent = true;
        status("Abriendo…", R.drawable.bg_busy);
        new Thread(() -> {
            GateClient.Result r = GateClient.open(gate);
            runOnUiThread(() -> {
                boolean ok = r == GateClient.Result.SENT;
                String m = ok && gate.type == GateConfig.Type.DEMO ? "Demo: orden simulada" : r.message;
                finishWith(m, ok ? R.drawable.bg_ok : R.drawable.bg_fail);
            });
        }).start();
    }

    private void status(String s, int bg) {
        text.setText(s);
        text.announceForAccessibility(s);
        GateWidget.show(this, id, gate, s, bg);
    }

    private void finishWith(String s, int bg) {
        if (isDestroyed()) return;
        status(s, bg);
        text.postDelayed(this::finish, 2500);
    }

    @Override protected void onDestroy() {
        cancel.cancel();
        if (gate != null) GateWidget.idle(this, id);
        super.onDestroy();
    }
}
