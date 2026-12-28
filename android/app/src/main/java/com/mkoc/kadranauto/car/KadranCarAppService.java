package com.mkoc.kadranauto.car;

import android.content.pm.ApplicationInfo;
import androidx.annotation.NonNull;
import androidx.car.app.CarAppService;
import androidx.car.app.Session;
import androidx.car.app.validation.HostValidator;

/**
 * Android for Cars App Library entry point for Kadran Auto.
 *
 * Registered honestly under androidx.car.app.category.WEATHER because Google Play
 * does not permit standalone GPS speedometers or custom gauge canvases on Android Auto.
 * Full speedometer gauges, RPM, and engine sound remain in the phone app (MainActivity).
 */
public final class KadranCarAppService extends CarAppService {

    @NonNull
    @Override
    public Session onCreateSession() {
        return new KadranCarSession();
    }

    @NonNull
    @Override
    public HostValidator createHostValidator() {
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            // Allow DHU and local Android Auto developer testing on debug builds only.
            return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR;
        }
        // Release builds accept only trusted Android Auto hosts.
        return new HostValidator.Builder(getApplicationContext())
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build();
    }
}
