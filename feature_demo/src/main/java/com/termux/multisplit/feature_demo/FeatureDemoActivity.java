package com.termux.multisplit.feature_demo;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public final class FeatureDemoActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setText("Feature demo split loaded.");
        setContentView(tv);
    }
}