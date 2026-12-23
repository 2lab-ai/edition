package ai.twolab.edition;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Target of the "Change server" launcher shortcut. Android starts a static shortcut with
 * FLAG_ACTIVITY_CLEAR_TASK, which would destroy MainActivity and the page in it. This activity
 * lives in a task of its own, takes that hit, and hands over to the running MainActivity.
 */
public final class ChangeServerActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startActivity(new Intent(MainActivity.ACTION_CHANGE_SERVER)
                .setClass(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
