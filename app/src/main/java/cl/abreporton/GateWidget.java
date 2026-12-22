package cl.abreporton;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

public class GateWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) idle(c, id);
    }

    @Override public void onDeleted(Context c, int[] ids) {
        for (int id : ids) Store.delete(c, id);
    }

    static void idle(Context c, int id) {
        GateConfig g = Store.load(c, id);
        String status = g == null ? "Toca para configurar"
                : g.type == GateConfig.Type.DEMO ? "Demo: toca para abrir" : "Toca para abrir";
        show(c, id, g, status, R.drawable.bg_idle);
    }

    static void show(Context c, int id, GateConfig g, String status, int background) {
        String name = g == null || g.name.isEmpty() ? "Portón" : g.name;
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.name, name);
        v.setTextViewText(R.id.status, status);
        v.setInt(R.id.root, "setBackgroundResource", background);
        v.setContentDescription(R.id.root, name + ". " + status);
        Intent i = new Intent(c, g == null ? ConfigActivity.class : OpenActivity.class)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        AppWidgetManager.getInstance(c).updateAppWidget(id, v);
    }
}
