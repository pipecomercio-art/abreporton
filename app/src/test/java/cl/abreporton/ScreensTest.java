package cl.abreporton;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "es-w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreensTest {
    private final Context c = RuntimeEnvironment.getApplication();

    private int widget() {
        return shadowOf(AppWidgetManager.getInstance(c)).createWidget(GateWidget.class, R.layout.widget);
    }
    private View view(int id) { return shadowOf(AppWidgetManager.getInstance(c)).getViewFor(id); }
    private String status(int id) { return ((TextView) view(id).findViewById(R.id.status)).getText().toString(); }
    private Intent target(int id) {
        view(id).performClick();
        return shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
    }
    private static GateConfig demo() { return new GateConfig(GateConfig.Type.DEMO, "Portón casa", "", "", "", ""); }

    @Test public void newWidgetOpensConfigAndDemoCanBeSaved() throws Exception {
        int id = widget();
        assertEquals("Toca para configurar", status(id));
        Intent i = target(id);
        assertEquals(ConfigActivity.class.getName(), i.getComponent().getClassName());
        ActivityController<ConfigActivity> a = Robolectric.buildActivity(ConfigActivity.class, i).setup();
        shadowOf(Looper.getMainLooper()).idle();
        shot(a.get().getWindow().getDecorView(), "config-demo");
        button(a.get().getWindow().getDecorView()).performClick();
        assertTrue(a.get().isFinishing());
        assertEquals(android.app.Activity.RESULT_OK, shadowOf(a.get()).getResultCode());
        assertEquals("Demo: toca para abrir", status(id));
        assertEquals(OpenActivity.class.getName(), target(id).getComponent().getClassName());
        shot(view(id), "widget-listo");
    }

    @Test public void invalidConfigIsNotSaved() throws Exception {
        int id = widget();
        ConfigActivity a = Robolectric.buildActivity(ConfigActivity.class,
                new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup().get();
        spinner(a.getWindow().getDecorView()).setSelection(GateConfig.Type.SHELLY_CLOUD.ordinal());
        shadowOf(Looper.getMainLooper()).idle();
        button(a.getWindow().getDecorView()).performClick();
        assertFalse(a.isFinishing());
        assertNull(Store.load(c, id));
        shot(a.getWindow().getDecorView(), "config-cloud-error");
    }

    @Test public void nothingIsSentWithoutAuthThenDemoCompletesAndResets() throws Exception {
        int id = widget();
        Store.save(c, id, demo());
        GateWidget.idle(c, id);
        ActivityController<OpenActivity> a = Robolectric.buildActivity(OpenActivity.class,
                new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)).setup();
        assertEquals("Demo: toca para abrir", status(id));
        java.lang.reflect.Method send = OpenActivity.class.getDeclaredMethod("send");
        send.setAccessible(true);
        send.invoke(a.get());
        assertEquals("Abriendo…", status(id));
        shot(view(id), "widget-abriendo");
        for (int i = 0; i < 40 && status(id).equals("Abriendo…"); i++) {
            Thread.sleep(100);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertEquals("Demo: orden simulada", status(id));
        shot(view(id), "widget-enviado");
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3));
        assertTrue(a.get().isFinishing());
        a.destroy();
        assertEquals("Demo: toca para abrir", status(id));
    }

    @Test public void mainScreenAndDeletion() throws Exception {
        shot(Robolectric.buildActivity(MainActivity.class).setup().get().getWindow().getDecorView(), "inicio");
        int id = widget();
        Store.save(c, id, demo());
        new GateWidget().onDeleted(c, new int[]{id});
        assertNull(Store.load(c, id));
    }

    private static Button button(View v) { return find(v, Button.class); }
    private static Spinner spinner(View v) { return find(v, Spinner.class); }
    private static <T extends View> T find(View v, Class<T> k) {
        if (v.getClass() == k) return k.cast(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            T t = find(((ViewGroup) v).getChildAt(i), k);
            if (t != null) return t;
        }
        return null;
    }
    private static void shot(View v, String name) throws Exception {
        if (v.getWidth() == 0 || v.getId() == R.id.root) {
            int s = View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY);
            v.measure(s, s);
            v.layout(0, 0, 300, 300);
        }
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File d = new File("build/screens");
        d.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(d, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }
}
