package com.termux.agentlauncher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;

public final class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        Button openTermux = new Button(this);
        openTermux.setText("Open Termux");
        openTermux.setOnClickListener(view -> launchTermux());

        FrameLayout.LayoutParams buttonLayout = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.END
        );
        int margin = dp(16);
        buttonLayout.setMargins(margin, margin, margin, 0);
        root.addView(openTermux, buttonLayout);
        setContentView(root);
    }

    private void launchTermux() {
        Intent launchIntent = getPackageManager().getLaunchIntentForPackage("com.termux");
        if (launchIntent == null) {
            Toast.makeText(this, "Termux is not installed.", Toast.LENGTH_LONG).show();
            return;
        }

        try {
            startActivity(launchIntent);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, "Unable to open Termux.", Toast.LENGTH_LONG).show();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
