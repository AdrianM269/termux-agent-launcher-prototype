package com.termux.multisplit.feature_darktheme;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class DarkThemeActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        TextView title = new TextView(this);
        title.setText("Dark Theme Split v0.1");
        title.setTextSize(18f);
        title.setTextColor(Color.WHITE);

        TextView info = new TextView(this);
        info.setText("Dark mode is active.\nSplit nr 2\nv0.1");
        info.setTextSize(14f);
        info.setTextColor(Color.LTGRAY);

        Button btn = new Button(this);
        btn.setText("Toggle Dark Mode");
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Visual feedback that the split is working
                info.setText("Dark mode toggled.\nSplit nr 2\nv0.1");
            }
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));
        root.setPadding(32, 32, 32, 32);
        root.addView(title);
        root.addView(info);
        root.addView(btn);
        setContentView(root);
    }
}