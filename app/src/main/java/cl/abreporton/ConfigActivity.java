package cl.abreporton;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.*;

public class ConfigActivity extends Activity {
    private int id;
    private LinearLayout form;
    private Spinner type;
    private EditText name, address, device, user, secret;
    private TextView error;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setResult(RESULT_CANCELED);
        id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return; }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setTitle("Configurar portón");

        form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        int p = (int) (20 * getResources().getDisplayMetrics().density);
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets s = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(p + s.left, p + s.top, p + s.right, p + s.bottom);
            return WindowInsets.CONSUMED;
        });

        int plain = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        name = field("Nombre", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        type = new Spinner(this);
        type.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, GateConfig.Type.values()));
        type.setContentDescription("Tipo de conexión");
        form.addView(type);
        address = field("", plain | InputType.TYPE_TEXT_VARIATION_URI);
        device = field("ID del dispositivo", plain);
        user = field("Usuario", plain);
        secret = field("", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        error = new TextView(this);
        error.setTextColor(0xFFD32F2F);
        form.addView(error);
        Button save = new Button(this);
        save.setText("Guardar");
        save.setOnClickListener(v -> save());
        form.addView(save);
        setContentView(scroll);

        GateConfig g = Store.load(this, id);
        name.setText(g == null ? "Portón" : g.name);
        if (g != null) {
            type.setSelection(g.type.ordinal());
            address.setText(g.address);
            device.setText(g.deviceId);
            user.setText(g.user);
            secret.setText(g.secret);
        }
        type.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> a, View v, int i, long l) { adapt(GateConfig.Type.values()[i]); }
            @Override public void onNothingSelected(AdapterView<?> a) {}
        });
    }

    private EditText field(String hint, int input) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(input);
        e.setSingleLine(true);
        // setSingleLine cambia la transformación; reponerla mantiene oculta la contraseña.
        if ((input & InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_PASSWORD)
            e.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        form.addView(e);
        return e;
    }

    private void adapt(GateConfig.Type t) {
        boolean cloud = t == GateConfig.Type.SHELLY_CLOUD, hook = t == GateConfig.Type.WEBHOOK;
        boolean demo = t == GateConfig.Type.DEMO;
        address.setVisibility(demo ? View.GONE : View.VISIBLE);
        address.setHint(cloud ? "Servidor, p. ej. shelly-00-eu.shelly.cloud" : hook ? "https://…" : "IP, p. ej. 192.168.1.50");
        device.setVisibility(cloud ? View.VISIBLE : View.GONE);
        user.setVisibility(t == GateConfig.Type.SHELLY_GEN1 ? View.VISIBLE : View.GONE);
        secret.setVisibility(demo ? View.GONE : View.VISIBLE);
        secret.setHint(cloud ? "auth_key" : hook ? "Token" : "Contraseña del Shelly (si tiene)");
        error.setText("");
    }

    private void save() {
        String n = text(name);
        GateConfig g = new GateConfig((GateConfig.Type) type.getSelectedItem(), n.isEmpty() ? "Portón" : n,
                text(address), text(device), text(user), text(secret));
        String problem = g.validate();
        if (problem == null) try {
            Store.save(this, id, g);
        } catch (java.security.GeneralSecurityException | java.io.IOException e) {
            problem = "No se pudo guardar la clave de forma segura";
        }
        if (problem != null) { error.setText(problem); return; }
        GateWidget.idle(this, id);
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
        finish();
    }

    private static String text(EditText e) { return e.getText().toString().trim(); }
}
