package com.mkoc.kadranauto;

import android.graphics.Color;
import android.os.Bundle;
import android.view.WindowManager;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.WindowInsetsControllerCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Initialize AndroidX SplashScreen before super.onCreate() for clean API 24-36 transition.
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);

        // Keep display awake and ensure hardware acceleration on older head units (e.g. ac8227l).
        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED);

        // Match native window and system bar icons to Kadran Auto's dark theme.
        getWindow().getDecorView().setBackgroundColor(Color.parseColor("#060709"));
        WindowInsetsControllerCompat insetsController =
            new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        insetsController.setAppearanceLightStatusBars(false);
        insetsController.setAppearanceLightNavigationBars(false);
    }
}
