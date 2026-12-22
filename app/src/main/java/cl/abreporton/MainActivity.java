package cl.abreporton;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        int p = (int) (28 * getResources().getDisplayMetrics().density);
        l.setPadding(p, p, p, p);
        TextView t = new TextView(this);
        t.setTextSize(18);
        t.setText("Pon el botón en tu pantalla de inicio y tócalo para configurarlo.\n\n"
                + "Para cambiarlo después, mantenlo presionado y elige Configurar.\n");
        Button add = new Button(this);
        add.setText("Agregar botón");
        add.setOnClickListener(v -> {
            AppWidgetManager m = getSystemService(AppWidgetManager.class);
            if (!m.isRequestPinAppWidgetSupported()
                    || !m.requestPinAppWidget(new ComponentName(this, GateWidget.class), null, null))
                Toast.makeText(this, "Mantén presionada la pantalla de inicio y elige Widgets", Toast.LENGTH_LONG).show();
        });
        l.addView(t);
        l.addView(add);
        setContentView(l);
    }
}
