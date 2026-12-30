package com.geo.studiodemo;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private TextView counter, status;
    private int count;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("demo", MODE_PRIVATE);
        count = prefs.getInt("count", 0);
        counter = findViewById(R.id.counter);
        status = findViewById(R.id.status);
        Button test = findViewById(R.id.test_button);
        Button reset = findViewById(R.id.reset_button);
        test.setOnClickListener(v -> {
            if (count < Integer.MAX_VALUE) count++;
            saveAndRender();
            counter.animate().cancel();
            counter.setScaleX(0.9f);
            counter.setScaleY(0.9f);
            counter.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
        });
        reset.setOnClickListener(v -> { count = 0; saveAndRender(); });
        render();
    }

    private void saveAndRender() {
        prefs.edit().putInt("count", count).apply();
        render();
    }

    private void render() {
        counter.setText(getString(R.string.count_format, count));
        status.setText(count > 0 ? R.string.status_success : R.string.status_ready);
    }
}
