package com.google.android.youtube;

import android.app.Activity;
import android.os.Bundle;

/** Runtime test harness screen (fake target, never shipped). */
public class ShortsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_shorts);
    }
}
