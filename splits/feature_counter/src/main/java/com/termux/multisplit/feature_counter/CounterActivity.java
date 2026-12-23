package com.termux.multisplit.feature_counter;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

public final class CounterActivity extends Activity {
    private int count = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        TextView title = new TextView(this);
        title.setText("Counter Split v0.1");
        title.setTextSize(18f);

        TextView counter = new TextView(this);
        counter.setText("Count: 0");

        Button btn = new Button(this);
        btn.setText("Press me");
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                count++;
                counter.setText("Count: " + count);
            }
        });

        TextView splitInfo = new TextView(this);
        splitInfo.setText("Split nr 1\nv0.1");
        splitInfo.setTextSize(14f);

        android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.addView(title);
        root.addView(counter);
        root.addView(btn);
        root.addView(splitInfo);
        setContentView(root);
    }
}