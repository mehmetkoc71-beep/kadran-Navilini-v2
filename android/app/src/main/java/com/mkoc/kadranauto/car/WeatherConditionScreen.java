package com.mkoc.kadranauto.car;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.Header;
import androidx.car.app.model.Pane;
import androidx.car.app.model.PaneTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.IconCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import com.mkoc.kadranauto.R;
import java.util.Locale;

/**
 * Primary Android Auto template screen under CATEGORY_WEATHER.
 *
 * Strictly complies with Android for Cars App Library 1.8.0 (Car API Level 7):
 * - Uses Header.Builder (non-deprecated API)
 * - PaneTemplate with at most 4 rows and 2 actions
 * - Low-frequency cached weather refresh (never spams template invalidate())
 */
public final class WeatherConditionScreen extends Screen implements DefaultLifecycleObserver {

    private boolean isLoading = false;
    @Nullable
    private CarWeatherRepository.Snapshot snapshot;
    @Nullable
    private String errorMessage;
    private boolean missingPermission = false;
    @Nullable
    private Location lastLocation;

    public WeatherConditionScreen(@NonNull CarContext carContext) {
        super(carContext);
        this.snapshot = CarWeatherRepository.getCached();
        getLifecycle().addObserver(this);
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        refreshData(false);
    }

    private void refreshData(boolean force) {
        if (!hasLocationPermission()) {
            missingPermission = true;
            isLoading = false;
            errorMessage = null;
            invalidate();
            return;
        }
        missingPermission = false;

        Location loc = resolveBestLastLocation();
        if (loc == null) {
            isLoading = false;
            if (snapshot == null) {
                errorMessage = "Henüz konum alınamadı. Telefondan Kadran Auto'yu açıp GPS'i başlatın.";
            }
            invalidate();
            return;
        }

        lastLocation = loc;
        if (!CarWeatherRepository.shouldRefetch(loc.getLatitude(), loc.getLongitude(), force)) {
            snapshot = CarWeatherRepository.getCached();
            isLoading = false;
            errorMessage = null;
            invalidate();
            return;
        }

        isLoading = true;
        errorMessage = null;
        invalidate();

        CarWeatherRepository.fetch(
                loc.getLatitude(),
                loc.getLongitude(),
                new CarWeatherRepository.Callback() {
                    @Override
                    public void onSuccess(@NonNull CarWeatherRepository.Snapshot fetched) {
                        snapshot = fetched;
                        isLoading = false;
                        errorMessage = null;
                        invalidate();
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        isLoading = false;
                        errorMessage = message;
                        invalidate();
                    }
                });
    }

    private boolean hasLocationPermission() {
        CarContext ctx = getCarContext();
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;
    }

    @Nullable
    private Location resolveBestLastLocation() {
        if (!hasLocationPermission()) {
            return null;
        }
        LocationManager lm =
                (LocationManager) getCarContext().getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            return null;
        }
        Location best = null;
        String[] providers = {
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        };
        for (String provider : providers) {
            try {
                Location candidate = lm.getLastKnownLocation(provider);
                if (candidate == null) continue;
                if (best == null || candidate.getTime() > best.getTime()) {
                    best = candidate;
                }
            } catch (SecurityException ignored) {
                // Permission may be revoked dynamically.
            }
        }
        return best;
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        CarIcon refreshIcon = new CarIcon.Builder(
                IconCompat.createWithResource(getCarContext(), R.drawable.ic_car_refresh))
                .build();

        Action refreshAction = new Action.Builder()
                .setIcon(refreshIcon)
                .setOnClickListener(() -> refreshData(true))
                .build();

        Header header = new Header.Builder()
                .setStartHeaderAction(Action.BACK)
                .setTitle("Kadran Auto • Kokpit Detayı")
                .addEndHeaderAction(refreshAction)
                .build();

        Pane.Builder paneBuilder = new Pane.Builder();

        if (isLoading && snapshot == null) {
            paneBuilder.setLoading(true);
            return new PaneTemplate.Builder(paneBuilder.build())
                    .setHeader(header)
                    .build();
        }

        if (missingPermission) {
            paneBuilder.setImage(CarGaugeRenderer.renderPlaceholderDial(
                    "İZİN", "GPS", "BEKLENİYOR", CarGaugeRenderer.COLOR_AMBER));
            paneBuilder.addRow(new Row.Builder()
                    .setTitle("Konum izni gerekli")
                    .addText("Hava ve sürüş uyarısı için telefondan Kadran Auto'yu açıp izin verin.")
                    .build());
            paneBuilder.addRow(new Row.Builder()
                    .setTitle("Bilgi")
                    .addText("Canlı hız kadranı güvenlik kuralları gereği telefon ekranında çalışır.")
                    .build());
        } else if (snapshot != null) {
            // Attach custom-rendered dark 3-dial cockpit cluster image (Pane.setImage, Car API >= 4)
            paneBuilder.setImage(CarGaugeRenderer.renderHeroCockpitPanel(snapshot));

            // Strictly 4 rows (PaneTemplate maximum)
            paneBuilder.addRow(new Row.Builder()
                    .setTitle(String.format(
                            Locale.US,
                            "%.1f°C • %s",
                            snapshot.temperatureC,
                            snapshot.conditionLabel))
                    .addText(String.format(Locale.US, "Hissedilen: %.1f°C", snapshot.feelsLikeC))
                    .build());

            paneBuilder.addRow(new Row.Builder()
                    .setTitle("Sürüş Uyarısı")
                    .addText(snapshot.drivingAdvisory)
                    .build());

            paneBuilder.addRow(new Row.Builder()
                    .setTitle("Rüzgar ve Nem")
                    .addText(String.format(
                            Locale.US,
                            "%.0f km/h rüzgar • %%%d nem",
                            snapshot.windKmh,
                            snapshot.humidityPct))
                    .build());

            String locText = lastLocation != null
                    ? String.format(
                            Locale.US,
                            "%.3f, %.3f (Open-Meteo)",
                            lastLocation.getLatitude(),
                            lastLocation.getLongitude())
                    : "Önbellek verisi (Open-Meteo)";
            paneBuilder.addRow(new Row.Builder()
                    .setTitle(errorMessage != null ? "Son bilinen veri" : "Konum Kaynağı")
                    .addText(errorMessage != null ? errorMessage : locText)
                    .build());
        } else {
            paneBuilder.setImage(CarGaugeRenderer.renderPlaceholderDial(
                    "KADRAN", "AUTO", "HAZIR", CarGaugeRenderer.COLOR_SKY));
            paneBuilder.addRow(new Row.Builder()
                    .setTitle("Veri bekleniyor")
                    .addText(errorMessage != null
                            ? errorMessage
                            : "Hava durumu bilgisi alınamadı. Yenile ile tekrar deneyin.")
                    .build());
            paneBuilder.addRow(new Row.Builder()
                    .setTitle("Android Auto Notu")
                    .addText("3D hız kadranı ve motor sesleri yalnızca telefon ekranında aktiftir.")
                    .build());
        }

        // Strictly 2 actions (PaneTemplate maximum)
        paneBuilder.addAction(new Action.Builder()
                .setTitle("Saatlik Tahmin")
                .setFlags(Action.FLAG_PRIMARY)
                .setOnClickListener(() -> getScreenManager().push(new HourlyForecastScreen(getCarContext())))
                .build());

        paneBuilder.addAction(new Action.Builder()
                .setTitle("Konum Özeti")
                .setOnClickListener(() -> getScreenManager().push(new LocationSummaryScreen(getCarContext())))
                .build());

        return new PaneTemplate.Builder(paneBuilder.build())
                .setHeader(header)
                .build();
    }
}
