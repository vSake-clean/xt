package com.vsake.evkalkulator;

import android.app.Activity;
import android.os.Bundle;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(T.BG);
        getWindow().setNavigationBarColor(T.BG);
        Screen s = new Screen(this, getSharedPreferences("ev2", MODE_PRIVATE));
        setContentView(s.root);
    }
}
