package com.mkoc.kadranauto.car;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.model.Action;
import androidx.car.app.model.Header;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import java.util.Locale;

/**
 * Driving-safe hourly forecast view capped at 6 rows for Android Auto.
 */
public final class HourlyForecastScreen extends Screen {

    public HourlyForecastScreen(@NonNull CarContext carContext) {
        super(carContext);
    }

    @NonNull
    @Override
    public Template onGetTemplate() {
        Header header = new Header.Builder()
                .setStartHeaderAction(Action.BACK)
                .setTitle("Saatlik Hava Tahmini")
                .build();

        ItemList.Builder listBuilder = new ItemList.Builder()
                .setNoItemsMessage("Henüz saatlik tahmin verisi yok. Ana ekrandaki yenile simgesine dokunun.");

        CarWeatherRepository.Snapshot snap = CarWeatherRepository.getCached();
        if (snap != null && !snap.hourly.isEmpty()) {
            int count = Math.min(6, snap.hourly.size());
            for (int i = 0; i < count; i++) {
                CarWeatherRepository.HourlyItem item = snap.hourly.get(i);
                String condition = CarWeatherRepository.describeWeatherCode(item.weatherCode, true);
                listBuilder.addItem(new Row.Builder()
                        .setTitle(String.format(
                                Locale.US,
                                "%s • %.1f°C • %s",
                                item.timeLabel,
                                item.temperatureC,
                                condition))
                        .addText(String.format(
                                Locale.US,
                                "Yağış: %%%d • Rüzgar: %.0f km/h",
                                item.precipitationProb,
                                item.windKmh))
                        .setImage(
                                CarGaugeRenderer.renderHourlyBadge(
                                        item.temperatureC, item.precipitationProb),
                                Row.IMAGE_TYPE_LARGE)
                        .build());
            }
        }

        return new ListTemplate.Builder()
                .setSingleList(listBuilder.build())
                .setHeader(header)
                .build();
    }
}
