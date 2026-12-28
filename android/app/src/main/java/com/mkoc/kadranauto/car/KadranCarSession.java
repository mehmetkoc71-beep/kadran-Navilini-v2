package com.mkoc.kadranauto.car;

import android.content.Intent;
import androidx.annotation.NonNull;
import androidx.car.app.Screen;
import androidx.car.app.Session;

/**
 * Creates the driving-safe weather & road advisory start screen for Android Auto.
 */
public final class KadranCarSession extends Session {

    @NonNull
    @Override
    public Screen onCreateScreen(@NonNull Intent intent) {
        return new CockpitGridScreen(getCarContext());
    }
}
