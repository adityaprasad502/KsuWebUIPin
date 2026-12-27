package app.pu94x.ksuwebuipin;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;

/** Home-screen shortcut target: runs a module's action in a sheet over the current screen. */
public final class ActionActivity extends Activity {

    private BottomSheet sheet;
    private boolean finished;
    private boolean covered;

    static Intent launchIntent(Context ctx, String id, String name) {
        return new Intent(ctx, ActionActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.fromParts("ksuaction", id, null))
                .putExtra(WebUIActivity.EXTRA_MODULE_ID, id)
                .putExtra(WebUIActivity.EXTRA_MODULE_NAME, name);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String id = getIntent().getStringExtra(WebUIActivity.EXTRA_MODULE_ID);
        // A restored screen must not run the action a second time.
        if (savedInstanceState != null || id == null || id.isEmpty() || id.contains("/")
                || id.equals(".") || id.contains("..")) {
            finish();
            return;
        }
        String name = getIntent().getStringExtra(WebUIActivity.EXTRA_MODULE_NAME);
        getWindow().setDecorFitsSystemWindows(false);
        sheet = new ActionSheet(this, ThemeTokens.of(this), id,
                name == null || name.isEmpty() ? id : name, this::onActionFinished);
        sheet.setOnDismissListener(d -> finish());
        sheet.show();
    }

    /** An action that opened another app has done its job, so nothing is left behind it. */
    @Override
    protected void onStop() {
        super.onStop();
        if (isChangingConfigurations() || !getSystemService(PowerManager.class).isInteractive()) {
            return;
        }
        if (finished) finish();
        else covered = true;
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        covered = false;
    }

    private void onActionFinished() {
        finished = true;
        if (covered) finish();
    }

    @Override
    protected void onDestroy() {
        if (sheet != null) {
            sheet.setOnDismissListener(null);
            sheet.dismiss();
        }
        super.onDestroy();
    }
}
