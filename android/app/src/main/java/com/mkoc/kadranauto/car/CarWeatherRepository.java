package com.mkoc.kadranauto.car;

import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Lightweight Open-Meteo HTTPS client and TTL cache for the Android Auto weather screens.
 * Mirrors the Turkish condition labels and driving advisories from the phone app.
 */
public final class CarWeatherRepository {

    public static final class HourlyItem {
        public final String timeLabel;
        public final double temperatureC;
        public final int weatherCode;
        public final int precipitationProb;
        public final double windKmh;

        public HourlyItem(
                String timeLabel,
                double temperatureC,
                int weatherCode,
                int precipitationProb,
                double windKmh) {
            this.timeLabel = timeLabel;
            this.temperatureC = temperatureC;
            this.weatherCode = weatherCode;
            this.precipitationProb = precipitationProb;
            this.windKmh = windKmh;
        }
    }

    public static final class Snapshot {
        public final double latitude;
        public final double longitude;
        public final double temperatureC;
        public final double feelsLikeC;
        public final double windKmh;
        public final int humidityPct;
        public final int weatherCode;
        public final boolean isDay;
        public final String conditionLabel;
        public final String drivingAdvisory;
        public final long fetchedAtMs;
        public final List<HourlyItem> hourly;

        public Snapshot(
                double latitude,
                double longitude,
                double temperatureC,
                double feelsLikeC,
                double windKmh,
                int humidityPct,
                int weatherCode,
                boolean isDay,
                String conditionLabel,
                String drivingAdvisory,
                long fetchedAtMs,
                List<HourlyItem> hourly) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.temperatureC = temperatureC;
            this.feelsLikeC = feelsLikeC;
            this.windKmh = windKmh;
            this.humidityPct = humidityPct;
            this.weatherCode = weatherCode;
            this.isDay = isDay;
            this.conditionLabel = conditionLabel;
            this.drivingAdvisory = drivingAdvisory;
            this.fetchedAtMs = fetchedAtMs;
            this.hourly = Collections.unmodifiableList(hourly);
        }
    }

    public interface Callback {
        void onSuccess(@NonNull Snapshot snapshot);
        void onError(@NonNull String message);
    }

    private static final long CACHE_TTL_MS = 5 * 60 * 1000L; // 5 minutes
    private static final int TIMEOUT_MS = 8000;
    private static final int MAX_HOURLY_ROWS = 6; // Strict ListTemplate driving safety cap

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static volatile Snapshot cachedSnapshot;

    private CarWeatherRepository() {}

    @Nullable
    public static Snapshot getCached() {
        return cachedSnapshot;
    }

    public static boolean shouldRefetch(double lat, double lon, boolean force) {
        Snapshot snap = cachedSnapshot;
        if (force || snap == null) {
            return true;
        }
        long ageMs = System.currentTimeMillis() - snap.fetchedAtMs;
        if (ageMs >= CACHE_TTL_MS) {
            return true;
        }
        double dLat = Math.abs(snap.latitude - lat);
        double dLon = Math.abs(snap.longitude - lon);
        return dLat > 0.08 || dLon > 0.08;
    }

    public static void fetch(double latitude, double longitude, @NonNull Callback callback) {
        EXECUTOR.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String urlStr = String.format(
                        Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                                + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,"
                                + "is_day,weather_code,wind_speed_10m"
                                + "&hourly=temperature_2m,weather_code,precipitation_probability,wind_speed_10m"
                                + "&forecast_hours=8&timezone=auto",
                        latitude,
                        longitude);
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(TIMEOUT_MS);
                conn.setReadTimeout(TIMEOUT_MS);

                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    postError(callback, "Hava durumu servisine ulaşılamadı (HTTP " + code + ").");
                    return;
                }

                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                }

                Snapshot parsed = parse(latitude, longitude, sb.toString());
                if (parsed == null) {
                    postError(callback, "Hava durumu verisi ayrıştırılamadı.");
                    return;
                }

                cachedSnapshot = parsed;
                MAIN_HANDLER.post(() -> callback.onSuccess(parsed));
            } catch (Exception e) {
                postError(callback, "İnternet bağlantısı kontrol edilemedi.");
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    private static void postError(@NonNull Callback callback, @NonNull String message) {
        MAIN_HANDLER.post(() -> callback.onError(message));
    }

    @Nullable
    private static Snapshot parse(double lat, double lon, String body) {
        try {
            JSONObject root = new JSONObject(body);
            JSONObject current = root.optJSONObject("current");
            if (current == null) {
                return null;
            }

            double temp = current.optDouble("temperature_2m", Double.NaN);
            double feels = current.optDouble("apparent_temperature", temp);
            double wind = current.optDouble("wind_speed_10m", 0.0);
            int humidity = current.optInt("relative_humidity_2m", 0);
            int weatherCode = current.optInt("weather_code", 0);
            boolean isDay = current.optInt("is_day", 1) == 1;
            if (Double.isNaN(temp)) {
                return null;
            }

            String condition = describeWeatherCode(weatherCode, isDay);
            String advisory = buildDrivingAdvisory(weatherCode, temp, wind);

            List<HourlyItem> hourlyItems = new ArrayList<>();
            JSONObject hourly = root.optJSONObject("hourly");
            if (hourly != null) {
                JSONArray times = hourly.optJSONArray("time");
                JSONArray temps = hourly.optJSONArray("temperature_2m");
                JSONArray codes = hourly.optJSONArray("weather_code");
                JSONArray pops = hourly.optJSONArray("precipitation_probability");
                JSONArray winds = hourly.optJSONArray("wind_speed_10m");
                if (times != null && temps != null && codes != null) {
                    int limit = Math.min(MAX_HOURLY_ROWS, times.length());
                    for (int i = 0; i < limit; i++) {
                        String rawTime = times.optString(i, "");
                        int tIdx = rawTime.indexOf('T');
                        String label = (tIdx >= 0 && rawTime.length() >= tIdx + 6)
                                ? rawTime.substring(tIdx + 1, tIdx + 6)
                                : rawTime;
                        double hTemp = temps.optDouble(i, Double.NaN);
                        int hCode = codes.optInt(i, 0);
                        int hPop = pops != null ? pops.optInt(i, 0) : 0;
                        double hWind = winds != null ? winds.optDouble(i, 0.0) : 0.0;
                        if (!Double.isNaN(hTemp)) {
                            hourlyItems.add(new HourlyItem(label, hTemp, hCode, hPop, hWind));
                        }
                    }
                }
            }

            return new Snapshot(
                    lat,
                    lon,
                    temp,
                    feels,
                    wind,
                    humidity,
                    weatherCode,
                    isDay,
                    condition,
                    advisory,
                    System.currentTimeMillis(),
                    hourlyItems);
        } catch (Exception e) {
            return null;
        }
    }

    @NonNull
    public static String describeWeatherCode(int code, boolean isDay) {
        if (code == 0) return isDay ? "Açık" : "Açık gece";
        if (code == 1) return isDay ? "Az bulutlu" : "Az bulutlu gece";
        if (code == 2) return "Parçalı bulutlu";
        if (code == 3) return "Kapalı";
        if (code == 45 || code == 48) return "Sisli";
        if (code == 51 || code == 53 || code == 55) return "Çisenti";
        if (code == 56 || code == 57) return "Dondurucu çisenti";
        if (code == 61 || code == 63 || code == 65) return "Yağmurlu";
        if (code == 66 || code == 67) return "Dondurucu yağmur";
        if (code == 71 || code == 73 || code == 75 || code == 77) return "Kar yağışlı";
        if (code == 80 || code == 81 || code == 82) return "Sağanak yağışlı";
        if (code == 85 || code == 86) return "Kar sağanağı";
        if (code == 95 || code == 96 || code == 99) return "Gök gürültülü fırtına";
        return "Değişken";
    }

    @NonNull
    public static String buildDrivingAdvisory(int code, double tempC, double windKmh) {
        if (code == 56 || code == 57 || code == 66 || code == 67) {
            return "Buzlanma riski yüksek! Hızı düşürün ve takip mesafesini artırın.";
        }
        if (tempC <= 2.0 && (code >= 51 && code <= 86)) {
            return "Düşük sıcaklık ve yağış: gizli buzlanmaya dikkat edin.";
        }
        if (code == 45 || code == 48) {
            return "Sis ve düşük görüş: sis farlarını açın, yavaş ilerleyin.";
        }
        if (code == 95 || code == 96 || code == 99) {
            return "Fırtına uyarısı: şiddetli yağış ve yan rüzgara dikkat edin.";
        }
        if (windKmh >= 45.0) {
            return "Kuvvetli yan rüzgar riski: özellikle köprü ve açık alanlarda dikkat.";
        }
        if (code >= 51 && code <= 82) {
            return "Islak zemin: fren mesafesini uzatın, ani manevradan kaçının.";
        }
        if (tempC <= 3.0) {
            return "Soğuk hava: köprü ve gölge yollarda buzlanma oluşabilir.";
        }
        return "Hava sürüşe uygun görünüyor.";
    }

    /**
     * Returns driving safety severity for cockpit ring colorization:
     * 0 = Uygun (emerald), 1 = Dikkat (amber), 2 = Riskli (rose).
     */
    public static int getSafetyLevel(int code, double tempC, double windKmh) {
        if (code == 56 || code == 57 || code == 66 || code == 67
                || code == 95 || code == 96 || code == 99
                || (tempC <= 2.0 && code >= 51 && code <= 86)) {
            return 2;
        }
        if (code == 45 || code == 48 || windKmh >= 45.0
                || (code >= 51 && code <= 82) || tempC <= 3.0) {
            return 1;
        }
        return 0;
    }

    @NonNull
    public static String formatBearing(float degrees) {
        float norm = ((degrees % 360f) + 360f) % 360f;
        String[] dirs = {"K", "KD", "D", "GD", "G", "GB", "B", "KB"};
        int idx = Math.round(norm / 45f) % 8;
        return String.format(Locale.US, "%s (%d°)", dirs[idx], Math.round(norm));
    }
}
