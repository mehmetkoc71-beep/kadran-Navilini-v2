package com.mkoc.kadranauto.car;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.model.Action;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.GridItem;
import androidx.car.app.model.GridTemplate;
import androidx.car.app.model.Header;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.Template;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.IconCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import com.mkoc.kadranauto.R;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Primary Android Auto cockpit-style dashboard built strictly with official
 * Android for Cars App Library templates (GridTemplate + GridItem.IMAGE_TYPE_LARGE).
 *
 * Visually echoes Kadran Auto's dark metallic dial cards while remaining 100% compliant
 * with CATEGORY_WEATHER rules: shows cached weather, driving safety status, and
 * low-frequency location/compass summary — NOT a real-time speedometer or WebView mirror.
 */
public final class CockpitGridScreen extends Screen implements DefaultLifecycleObserver {

    private boolean isLoading = false;
    private boolean missingPermission = false;
    @Nullable
    private CarWeatherRepository.Snapshot snapshot;
    @Nullable
    private String errorMessage;
    @Nullable
    private Location lastLocation;

    public CockpitGridScreen(@NonNull CarContext carContext) {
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
                errorMessage = "Telefondan GPS başlatın";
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

    private int resolveGridLimit() {
        try {
            ConstraintManager cm = getCarContext().getCarService(ConstraintManager.class);
            int hostLimit = cm.getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_GRID);
            return Math.max(1, Math.min(6, hostLimit));
        } catch (Exception ignored) {
            return 6;
        }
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
                .setStartHeaderAction(Action.APP_ICON)
                .setTitle("Kadran Auto • Kokpit")
                .addEndHeaderAction(refreshAction)
                .build();

        if (isLoading && snapshot == null) {
            return new GridTemplate.Builder()
                    .setHeader(header)
                    .setLoading(true)
                    .build();
        }

        List<GridItem> items = new ArrayList<>();

        if (missingPermission) {
            items.add(new GridItem.Builder()
                    .setTitle("Konum İzni")
                    .setText("Telefondan izin verin")
                    .setImage(
                            CarGaugeRenderer.renderPlaceholderDial(
                                    "İZİN", "GPS", "BEKLENİYOR", CarGaugeRenderer.COLOR_AMBER),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new WeatherConditionScreen(getCarContext())))
                    .build());
            items.add(new GridItem.Builder()
                    .setTitle("Yol Özeti")
                    .setText("Detayları aç")
                    .setImage(
                            CarGaugeRenderer.renderPlaceholderDial(
                                    "KOKPİT", "AUTO", "HAVA", CarGaugeRenderer.COLOR_SKY),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new WeatherConditionScreen(getCarContext())))
                    .build());
            items.add(new GridItem.Builder()
                    .setTitle("Konum Özeti")
                    .setText("Pusula ve rakım")
                    .setImage(
                            CarGaugeRenderer.renderCompassDial(false, 0f, null, null),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new LocationSummaryScreen(getCarContext())))
                    .build());
        } else if (snapshot != null) {
            int safety = CarWeatherRepository.getSafetyLevel(
                    snapshot.weatherCode, snapshot.temperatureC, snapshot.windKmh);
            @ColorInt int tempAccent = CarGaugeRenderer.temperatureAccent(snapshot.temperatureC);
            @ColorInt int feelsAccent = CarGaugeRenderer.temperatureAccent(snapshot.feelsLikeC);
            @ColorInt int windAccent = snapshot.windKmh >= 45
                    ? CarGaugeRenderer.COLOR_ROSE
                    : (snapshot.windKmh >= 25 ? CarGaugeRenderer.COLOR_AMBER : CarGaugeRenderer.COLOR_SKY);

            float tempRatio = (float) ((snapshot.temperatureC + 10.0) / 55.0);
            float feelsRatio = (float) ((snapshot.feelsLikeC + 10.0) / 55.0);
            float windRatio = (float) (snapshot.windKmh / 80.0);
            float humRatio = snapshot.humidityPct / 100f;

            // 1. Sıcaklık Kadranı -> Detaylı Kokpit Özeti
            items.add(new GridItem.Builder()
                    .setTitle(String.format(Locale.US, "%.1f°C", snapshot.temperatureC))
                    .setText(snapshot.conditionLabel)
                    .setImage(
                            CarGaugeRenderer.renderDialGaugeCard(
                                    "SICAKLIK",
                                    String.format(Locale.US, "%.0f°", snapshot.temperatureC),
                                    "°C",
                                    tempRatio,
                                    tempAccent,
                                    false),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new WeatherConditionScreen(getCarContext())))
                    .build());

            // 2. Rüzgar Kadranı -> Detaylı Kokpit Özeti
            items.add(new GridItem.Builder()
                    .setTitle("Rüzgar")
                    .setText(String.format(Locale.US, "%.0f km/h", snapshot.windKmh))
                    .setImage(
                            CarGaugeRenderer.renderDialGaugeCard(
                                    "RÜZGAR",
                                    String.format(Locale.US, "%.0f", snapshot.windKmh),
                                    "km/h",
                                    windRatio,
                                    windAccent,
                                    true),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new WeatherConditionScreen(getCarContext())))
                    .build());

            // 3. Nem Kadranı -> Detaylı Kokpit Özeti
            items.add(new GridItem.Builder()
                    .setTitle("Nem")
                    .setText(String.format(Locale.US, "%%%d", snapshot.humidityPct))
                    .setImage(
                            CarGaugeRenderer.renderDialGaugeCard(
                                    "NEM",
                                    String.format(Locale.US, "%%%d", snapshot.humidityPct),
                                    "ORAN",
                                    humRatio,
                                    CarGaugeRenderer.COLOR_EMERALD,
                                    false),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new WeatherConditionScreen(getCarContext())))
                    .build());

            // 4. Hissedilen Kadranı -> Saatlik Tahmin
            items.add(new GridItem.Builder()
                    .setTitle("Saatlik Tahmin")
                    .setText(String.format(Locale.US, "Hissedilen %.0f°C", snapshot.feelsLikeC))
                    .setImage(
                            CarGaugeRenderer.renderDialGaugeCard(
                                    "HİSSEDİLEN",
                                    String.format(Locale.US, "%.0f°", snapshot.feelsLikeC),
                                    "SAATLİK",
                                    feelsRatio,
                                    feelsAccent,
                                    false),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new HourlyForecastScreen(getCarContext())))
                    .build());

            // 5. Yol Güvenliği Halkası -> Detaylı Kokpit Özeti
            String safetyTitle = safety == 2 ? "Riskli Hava" : (safety == 1 ? "Dikkatli Sürüş" : "Sürüşe Uygun");
            items.add(new GridItem.Builder()
                    .setTitle(safetyTitle)
                    .setText("Yol ve sürüş uyarısı")
                    .setImage(CarGaugeRenderer.renderSafetyDialCard(safety), GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new WeatherConditionScreen(getCarContext())))
                    .build());

            // 6. Pusula & Konum Özeti (seyrek güncelleme >= 5 sn)
            boolean hasBearing = lastLocation != null && lastLocation.hasBearing();
            float bearing = hasBearing ? lastLocation.getBearing() : 0f;
            String altText = (lastLocation != null && lastLocation.hasAltitude())
                    ? String.format(Locale.US, "%.0f m", lastLocation.getAltitude())
                    : null;
            String accText = (lastLocation != null && lastLocation.hasAccuracy())
                    ? String.format(Locale.US, "±%.0f m", lastLocation.getAccuracy())
                    : null;
            items.add(new GridItem.Builder()
                    .setTitle("Pusula & Konum")
                    .setText(hasBearing ? CarWeatherRepository.formatBearing(bearing) : "Seyrek konum özeti")
                    .setImage(
                            CarGaugeRenderer.renderCompassDial(hasBearing, bearing, altText, accText),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new LocationSummaryScreen(getCarContext())))
                    .build());
        } else {
            items.add(new GridItem.Builder()
                    .setTitle("Veri Bekleniyor")
                    .setText(errorMessage != null ? errorMessage : "Yenile simgesine dokunun")
                    .setImage(
                            CarGaugeRenderer.renderPlaceholderDial(
                                    "BAĞLANTI", "--", "AÇIK ALAN", CarGaugeRenderer.COLOR_SKY),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> refreshData(true))
                    .build());
            items.add(new GridItem.Builder()
                    .setTitle("Kokpit Detayı")
                    .setText("Bilgi ve durum ekranı")
                    .setImage(
                            CarGaugeRenderer.renderPlaceholderDial(
                                    "KADRAN", "AUTO", "ÖZET", CarGaugeRenderer.COLOR_EMERALD),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new WeatherConditionScreen(getCarContext())))
                    .build());
            items.add(new GridItem.Builder()
                    .setTitle("Pusula & Konum")
                    .setText("Seyrek konum özeti")
                    .setImage(
                            CarGaugeRenderer.renderCompassDial(false, 0f, null, null),
                            GridItem.IMAGE_TYPE_LARGE)
                    .setOnClickListener(() -> getScreenManager().push(new LocationSummaryScreen(getCarContext())))
                    .build());
        }

        int maxItems = resolveGridLimit();
        ItemList.Builder listBuilder = new ItemList.Builder();
        for (int i = 0; i < Math.min(maxItems, items.size()); i++) {
            listBuilder.addItem(items.get(i));
        }

        return new GridTemplate.Builder()
                .setHeader(header)
                .setSingleList(listBuilder.build())
                .build();
    }
}
