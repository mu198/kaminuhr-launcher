package de.mu1989.kaminuhr;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Zeigt die Bestaetigung zur Installation des Updates an. */
public class UpdateEmpfaenger extends BroadcastReceiver {
    @Override public void onReceive(Context ctx, Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent bestaetigen = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (bestaetigen != null) { bestaetigen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(bestaetigen); }
        }
    }
}
