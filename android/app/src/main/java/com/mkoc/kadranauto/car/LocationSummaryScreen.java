package com.mkoc.kadranauto.car;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.Header;
import androidx.car.app.model.Pane;
import androidx.car.app.model.PaneTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import java.util.Locale;

/**
 * Low-frequency location snapshot screen for Android Auto.
 *
 * Intentionally throttles UI refreshes (>= 5 seconds) to respect Google's driver distraction
 * template guidelines. Clearly states that continuous real-time speedometer gauges are NOT
 * provided on Android Auto templates and run only on the phone screen.
 */
public final class LocationSummaryScreen extends Screen
        implements DefaultLifecycleObserver, LocationListener {

    private static final long MIN_UI_REFRESH_MS = 5000L;

    @Nullable
    private LocationManager locationManager;
    @Nullable
    private Location latestLocation;
    private long lastInvalidateMs = 0L;

    public LocationSummaryScreen(@NonNull CarContext carContext) {
        super(carContext);
        getLifecycle().addObserver(this);
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        if (!hasPermission()) {
            invalidate();
            return;
        }
        locationManager =
                (LocationManager) getCarContext().getSystemService(Context.LOCATION_SERVICE);
        if (locationManager == null) {
            return;
        }
        try {
            Location last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last == null) {
                last = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            }
            if (last != null) {
                latestLocation = last;
            }
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        MIN_UI_REFRESH_MS,
                        10f,
                        this,
                        Looper.getMainLooper());
            }
        } catch (SecurityException ignored) {
            // Permission may be revoked while backgrounded.
        }
        invalidate();
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        if (locationManager != null) {
            try {
                locationManager.removeUpdates(this);
            } catch (SecurityException ignored) {
                // Safe no-op.
            }
        }
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        latestLocation = location;
        long now = System.currentTimeMillis();
        if (now - lastInvalidateMs >= MIN_UI_REFRESH_MS) {
            lastInvalidateMs = now;
            invalidate();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onStatusChanged(String provider, int status, Bundle extras) {}

    @Override
    public void onProviderEnabled(@NonNull String provider) {}

    @Override
    public void onProviderDisabled(@NonNull String provider) {}

    private boolean hasPermission() {
        CarContext ctx = getCarContext();
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        Header header = new Header.Builder()
                .setStartHeaderAction(Action.BACK)
                .setTitle("Konum Özeti (Seyrek)")
                .build();

        Pane.Builder pane = new Pane.Builder();

        if (!hasPermission()) {
            pane.setImage(CarGaugeRenderer.renderPlaceholderDial(
                    "İZİN", "GPS", "BEKLENİYOR", CarGaugeRenderer.COLOR_AMBER));
            pane.addRow(new Row.Builder()
                    .setTitle("Konum izni yok")
                    .addText("İzin vermek için telefonunuzdan Kadran Auto uygulamasını açın.")
                    .build());
        } else if (latestLocation == null) {
            pane.setImage(CarGaugeRenderer.renderCompassDial(false, 0f, null, null));
            pane.addRow(new Row.Builder()
                    .setTitle("GPS sinyali bekleniyor")
                    .addText("Açık alanda birkaç saniye bekleyin.")
                    .build());
        } else {
            String altText = latestLocation.hasAltitude()
                    ? String.format(Locale.US, "%.0f m", latestLocation.getAltitude())
                    : "Bilinmiyor";
            boolean hasBearing = latestLocation.hasBearing();
            float bearingDeg = hasBearing ? latestLocation.getBearing() : 0f;
            String bearingText = hasBearing
                    ? CarWeatherRepository.formatBearing(bearingDeg)
                    : "Sabit";
            String accText = latestLocation.hasAccuracy()
                    ? String.format(Locale.US, "±%.0f m", latestLocation.getAccuracy())
                    : "Bilinmiyor";
            String speedText = latestLocation.hasSpeed()
                    ? String.format(Locale.US, "%.0f km/h (seyrek bilgi)", latestLocation.getSpeed() * 3.6f)
                    : "Ölçülemedi";

            pane.setImage(CarGaugeRenderer.renderCompassDial(
                    hasBearing,
                    bearingDeg,
                    latestLocation.hasAltitude() ? altText : null,
                    latestLocation.hasAccuracy() ? accText : null));

            pane.addRow(new Row.Builder()
                    .setTitle("Rakım ve Yön")
                    .addText(altText + " • " + bearingText)
                    .build());
            pane.addRow(new Row.Builder()
                    .setTitle("GPS Doğruluğu")
                    .addText(accText)
                    .build());
            pane.addRow(new Row.Builder()
                    .setTitle("Konum Hızı (Anlık Kadran Değil)")
                    .addText(speedText)
                    .build());
        }

        pane.addRow(new Row.Builder()
                .setTitle("Sürüş Güvenliği Notu")
                .addText("Canlı hız göstergesi ve devir saatleri yalnızca telefon uygulamasında sunulur.")
                .build());

        return new PaneTemplate.Builder(pane.build())
                .setHeader(header)
                .build();
    }
}
