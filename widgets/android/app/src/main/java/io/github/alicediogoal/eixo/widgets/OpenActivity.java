package io.github.alicediogoal.eixo.widgets;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/** Abre o Eixo instalado (ou o navegador) e agenda uma atualização para pegar o que ela anotar. */
public final class OpenActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://alicediogoal.github.io/eixo/"))
                .addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // O app instalado pelo Chrome é um "WebAPK"; sem apontar para ele, o Android 12+ abriria o navegador
        for (ResolveInfo r : getPackageManager().queryIntentActivities(i, PackageManager.MATCH_ALL))
            if (r.activityInfo.packageName.contains("webapk")) { i.setPackage(r.activityInfo.packageName); break; }
        try { startActivity(i); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "Nenhum navegador encontrado.", Toast.LENGTH_LONG).show(); }
        SyncJob.soon(this, 90_000);
        finish();
    }
}
