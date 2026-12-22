package com.termux.multisplit;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class SplitPickerActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String[] splits = getIntent().getStringArrayExtra("splits");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);

        TextView title = new TextView(this);
        title.setText("Select a split to remove:");
        title.setTextSize(16f);
        root.addView(title);

        if (splits != null) {
            for (String split : splits) {
                Button btn = new Button(this);
                btn.setText(split);
                btn.setOnClickListener(v -> {
                    Intent result = new Intent();
                    result.putExtra("selected_split", split);
                    setResult(RESULT_OK, result);
                    finish();
                });
                root.addView(btn);
            }
        }

        Button cancel = new Button(this);
        cancel.setText("Cancel");
        cancel.setOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });
        root.addView(cancel);

        setContentView(root);
    }
}