package com.soumili.ai;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 48, 32, 32);

        TextView title = new TextView(this);
        title.setText("Soumili AI");
        title.setTextSize(28);
        layout.addView(title);

        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, 24, 0, 0);
        layout.addView(status);

        setContentView(layout);
        updateStatus();
    }

    private void updateStatus() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            status.setText("মাইক্রোফোনের অনুমতি আছে। ভয়েস ইঞ্জিন এখনো যুক্ত করা হয়নি।");
        } else {
            status.setText("Soumili AI প্রস্তুতির পর্যায়ে আছে। পরবর্তী ধাপে মাইক্রোফোন অনুমতি ও ভয়েস ইঞ্জিন যুক্ত হবে।");
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 100);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 100) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                status.setText("মাইক্রোফোনের অনুমতি পাওয়া গেছে। ভয়েস ইঞ্জিন পরবর্তী ধাপে যুক্ত হবে।");
            } else {
                status.setText("মাইক্রোফোন অনুমতি দেওয়া হয়নি।");
            }
        }
    }
}
