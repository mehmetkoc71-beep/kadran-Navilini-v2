package com.mkoc.kadranauto.car;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.car.app.model.CarIcon;
import androidx.core.graphics.drawable.IconCompat;
import java.util.Locale;

/**
 * Renders Kadran Auto's signature dark cockpit aesthetic (#060709 cavity, metallic bezel,
 * tabular gauge typography, sky/emerald/amber/rose arc accents) into official CarIcon bitmaps
 * for Android for Cars App Library templates (GridTemplate, PaneTemplate, ListTemplate).
 *
 * Strictly complies with Android Auto rules: these are static/low-frequency template visuals
 * representing real weather, driving safety, and throttled location summaries — NOT a live
 * WebView mirror or real-time speedometer canvas.
 */
public final class CarGaugeRenderer {

    // Palette matching Kadran Auto's phone UI
    @ColorInt public static final int COLOR_BG_OUTER = Color.parseColor("#060709");
    @ColorInt public static final int COLOR_BG_PANEL = Color.parseColor("#0B1018");
    @ColorInt public static final int COLOR_DIAL_CENTER = Color.parseColor("#131C2B");
    @ColorInt public static final int COLOR_DIAL_EDGE = Color.parseColor("#070A10");
    @ColorInt public static final int COLOR_BEZEL_LIGHT = Color.parseColor("#475569");
    @ColorInt public static final int COLOR_BEZEL_DARK = Color.parseColor("#1E293B");
    @ColorInt public static final int COLOR_TRACK = Color.parseColor("#1F2937");
    @ColorInt public static final int COLOR_TICK = Color.parseColor("#64748B");
    @ColorInt public static final int COLOR_TICK_MAJOR = Color.parseColor("#CBD5E1");
    @ColorInt public static final int COLOR_TEXT_MAIN = Color.parseColor("#F8FAFC");
    @ColorInt public static final int COLOR_TEXT_MUTED = Color.parseColor("#94A3B8");
    @ColorInt public static final int COLOR_SKY = Color.parseColor("#0EA5E9");
    @ColorInt public static final int COLOR_EMERALD = Color.parseColor("#10B981");
    @ColorInt public static final int COLOR_AMBER = Color.parseColor("#F59E0B");
    @ColorInt public static final int COLOR_ROSE = Color.parseColor("#F43F5E");

    private static final float START_ANGLE = 135f;
    private static final float SWEEP_ANGLE = 270f;

    private CarGaugeRenderer() {}

    @NonNull
    public static CarIcon renderDialGaugeCard(
            @NonNull String microLabel,
            @NonNull String valueText,
            @NonNull String unitText,
            float normalizedRatio,
            @ColorInt int accentColor,
            boolean showDangerTail) {
        final int size = 256;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        // Rounded dark cockpit tile background
        drawRoundedCockpitBg(canvas, size, size, 32f);

        float cx = size * 0.5f;
        float cy = size * 0.50f;
        float radius = size * 0.42f;
        drawSingleDial(
                canvas,
                cx,
                cy,
                radius,
                microLabel,
                valueText,
                unitText,
                clamp01(normalizedRatio),
                accentColor,
                showDangerTail,
                true);

        return new CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build();
    }

    @NonNull
    public static CarIcon renderSafetyDialCard(int safetyLevel) {
        String label;
        @ColorInt int accent;
        float ratio;
        if (safetyLevel == 2) {
            label = "RİSKLİ";
            accent = COLOR_ROSE;
            ratio = 0.94f;
        } else if (safetyLevel == 1) {
            label = "DİKKAT";
            accent = COLOR_AMBER;
            ratio = 0.62f;
        } else {
            label = "UYGUN";
            accent = COLOR_EMERALD;
            ratio = 0.25f;
        }
        return renderDialGaugeCard("YOL DURUMU", label, "GÜVENLİK", ratio, accent, true);
    }

    @NonNull
    public static CarIcon renderPlaceholderDial(
            @NonNull String microLabel,
            @NonNull String centerText,
            @NonNull String unitText,
            @ColorInt int accentColor) {
        return renderDialGaugeCard(microLabel, centerText, unitText, 0.0f, accentColor, false);
    }

    @NonNull
    public static CarIcon renderHeroCockpitPanel(
            @NonNull CarWeatherRepository.Snapshot snapshot) {
        final int width = 520;
        final int height = 340;
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        drawRoundedCockpitBg(canvas, width, height, 30f);

        // Subtle horizon highlight line matching phone cluster
        Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimPaint.setColor(Color.argb(40, 14, 165, 233));
        rimPaint.setStrokeWidth(2f);
        canvas.drawLine(36f, 24f, width - 36f, 24f, rimPaint);

        // Header brand micro-label
        Paint brandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        brandPaint.setColor(COLOR_TEXT_MUTED);
        brandPaint.setTextSize(15f);
        brandPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        brandPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("KADRAN AUTO • KOKPİT ÖZETİ", width * 0.5f, 44f, brandPaint);

        int safety = CarWeatherRepository.getSafetyLevel(
                snapshot.weatherCode, snapshot.temperatureC, snapshot.windKmh);
        @ColorInt int tempAccent = temperatureAccent(snapshot.temperatureC);
        @ColorInt int windAccent = snapshot.windKmh >= 45 ? COLOR_ROSE : (snapshot.windKmh >= 25 ? COLOR_AMBER : COLOR_SKY);
        @ColorInt int safetyAccent = safety == 2 ? COLOR_ROSE : (safety == 1 ? COLOR_AMBER : COLOR_EMERALD);

        float tempRatio = clamp01((float) ((snapshot.temperatureC + 10.0) / 55.0));
        float windRatio = clamp01((float) (snapshot.windKmh / 80.0));
        float humRatio = clamp01(snapshot.humidityPct / 100f);

        // Left small dial: Wind
        drawSingleDial(
                canvas,
                96f,
                172f,
                74f,
                "RÜZGAR",
                String.format(Locale.US, "%.0f", snapshot.windKmh),
                "km/h",
                windRatio,
                windAccent,
                true,
                false);

        // Center large hero dial: Temperature
        drawSingleDial(
                canvas,
                width * 0.5f,
                164f,
                104f,
                "SICAKLIK",
                String.format(Locale.US, "%.0f°", snapshot.temperatureC),
                snapshot.conditionLabel.toUpperCase(Locale.forLanguageTag("tr-TR")),
                tempRatio,
                tempAccent,
                false,
                true);

        // Right small dial: Humidity
        drawSingleDial(
                canvas,
                width - 96f,
                172f,
                74f,
                "NEM",
                String.format(Locale.US, "%%%d", snapshot.humidityPct),
                "ORAN",
                humRatio,
                COLOR_EMERALD,
                false,
                false);

        // Bottom driving advisory status bar
        RectF pill = new RectF(32f, height - 58f, width - 32f, height - 18f);
        Paint pillBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillBg.setColor(Color.argb(46, Color.red(safetyAccent), Color.green(safetyAccent), Color.blue(safetyAccent)));
        canvas.drawRoundRect(pill, 16f, 16f, pillBg);

        Paint pillBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillBorder.setStyle(Paint.Style.STROKE);
        pillBorder.setStrokeWidth(2f);
        pillBorder.setColor(safetyAccent);
        canvas.drawRoundRect(pill, 16f, 16f, pillBorder);

        Paint pillText = new Paint(Paint.ANTI_ALIAS_FLAG);
        pillText.setColor(COLOR_TEXT_MAIN);
        pillText.setTextSize(17f);
        pillText.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        pillText.setTextAlign(Paint.Align.CENTER);
        String safetyText = safety == 2
                ? "DURUM: RİSKLİ  •  YAVAŞLAYIN"
                : (safety == 1 ? "DURUM: DİKKAT  •  TAKİP MESAFESİ" : "DURUM: SÜRÜŞE UYGUN");
        canvas.drawText(safetyText, width * 0.5f, pill.centerY() + 6f, pillText);

        return new CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build();
    }

    @NonNull
    public static CarIcon renderCompassDial(
            boolean hasBearing,
            float bearingDeg,
            @Nullable String altitudeText,
            @Nullable String accuracyText) {
        final int size = 320;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        drawRoundedCockpitBg(canvas, size, size, 36f);

        float cx = size * 0.5f;
        float cy = size * 0.46f;
        float radius = size * 0.37f;

        drawBezelAndFace(canvas, cx, cy, radius);

        // Degree ticks
        Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 36; i++) {
            double rad = Math.toRadians(i * 10 - 90);
            boolean major = (i % 9 == 0);
            boolean mid = (i % 3 == 0);
            float innerR = major ? radius * 0.72f : (mid ? radius * 0.79f : radius * 0.84f);
            float outerR = radius * 0.90f;
            tickPaint.setColor(major ? COLOR_SKY : (mid ? COLOR_TICK_MAJOR : COLOR_TICK));
            tickPaint.setStrokeWidth(major ? 3.5f : 1.8f);
            canvas.drawLine(
                    cx + (float) Math.cos(rad) * innerR,
                    cy + (float) Math.sin(rad) * innerR,
                    cx + (float) Math.cos(rad) * outerR,
                    cy + (float) Math.sin(rad) * outerR,
                    tickPaint);
        }

        // Turkish cardinal markers: K, D, G, B
        Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardPaint.setTextAlign(Paint.Align.CENTER);
        cardPaint.setTextSize(20f);
        cardPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        drawCardinal(canvas, cx, cy, radius * 0.58f, -90, "K", COLOR_SKY, cardPaint);
        drawCardinal(canvas, cx, cy, radius * 0.58f, 0, "D", COLOR_TEXT_MAIN, cardPaint);
        drawCardinal(canvas, cx, cy, radius * 0.58f, 90, "G", COLOR_TEXT_MAIN, cardPaint);
        drawCardinal(canvas, cx, cy, radius * 0.58f, 180, "B", COLOR_TEXT_MAIN, cardPaint);

        // Directional arrow pointing to current GPS bearing
        if (hasBearing) {
            canvas.save();
            canvas.rotate(bearingDeg, cx, cy);
            Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            arrowPaint.setColor(COLOR_SKY);
            arrowPaint.setStyle(Paint.Style.FILL);
            android.graphics.Path path = new android.graphics.Path();
            path.moveTo(cx, cy - radius * 0.54f);
            path.lineTo(cx + 15f, cy - 10f);
            path.lineTo(cx, cy - 22f);
            path.lineTo(cx - 15f, cy - 10f);
            path.close();
            canvas.drawPath(path, arrowPaint);
            canvas.restore();
        }

        // Center degree pill
        Paint centerBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        centerBg.setColor(COLOR_BG_OUTER);
        canvas.drawCircle(cx, cy, 34f, centerBg);
        Paint centerRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        centerRing.setStyle(Paint.Style.STROKE);
        centerRing.setStrokeWidth(2.5f);
        centerRing.setColor(hasBearing ? COLOR_SKY : COLOR_BEZEL_LIGHT);
        canvas.drawCircle(cx, cy, 34f, centerRing);

        Paint degPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        degPaint.setColor(COLOR_TEXT_MAIN);
        degPaint.setTextSize(19f);
        degPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        degPaint.setTextAlign(Paint.Align.CENTER);
        String degLabel = hasBearing
                ? String.format(Locale.US, "%d°", Math.round(((bearingDeg % 360f) + 360f) % 360f))
                : "--";
        canvas.drawText(degLabel, cx, cy + 7f, degPaint);

        // Bottom altitude / GPS accuracy bar
        Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerPaint.setColor(COLOR_TEXT_MUTED);
        footerPaint.setTextSize(17f);
        footerPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        footerPaint.setTextAlign(Paint.Align.CENTER);
        String altPart = altitudeText != null ? altitudeText : "Rakım --";
        String accPart = accuracyText != null ? accuracyText : "±-- m";
        canvas.drawText(altPart + "  •  " + accPart, cx, size - 22f, footerPaint);

        return new CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build();
    }

    @NonNull
    public static CarIcon renderHourlyBadge(double temperatureC, int precipitationProb) {
        final int size = 128;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        float cx = size * 0.5f;
        float cy = size * 0.5f;
        float radius = size * 0.44f;

        drawBezelAndFace(canvas, cx, cy, radius);

        @ColorInt int accent = precipitationProb >= 50
                ? COLOR_SKY
                : temperatureAccent(temperatureC);

        RectF arcRect = new RectF(cx - radius * 0.80f, cy - radius * 0.80f, cx + radius * 0.80f, cy + radius * 0.80f);
        Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(8f);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setColor(COLOR_TRACK);
        canvas.drawArc(arcRect, START_ANGLE, SWEEP_ANGLE, false, track);

        Paint prog = new Paint(Paint.ANTI_ALIAS_FLAG);
        prog.setStyle(Paint.Style.STROKE);
        prog.setStrokeWidth(8f);
        prog.setStrokeCap(Paint.Cap.ROUND);
        prog.setColor(accent);
        float sweep = Math.max(18f, SWEEP_ANGLE * clamp01(precipitationProb / 100f));
        canvas.drawArc(arcRect, START_ANGLE, sweep, false, prog);

        Paint tempPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tempPaint.setColor(COLOR_TEXT_MAIN);
        tempPaint.setTextSize(30f);
        tempPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        tempPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(String.format(Locale.US, "%.0f°", temperatureC), cx, cy + 8f, tempPaint);

        Paint popPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        popPaint.setColor(accent);
        popPaint.setTextSize(15f);
        popPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        popPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(String.format(Locale.US, "%%%d", precipitationProb), cx, cy + 32f, popPaint);

        return new CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build();
    }

    @ColorInt
    public static int temperatureAccent(double tempC) {
        if (tempC <= 3.0) return COLOR_SKY;
        if (tempC <= 22.0) return COLOR_EMERALD;
        if (tempC <= 30.0) return COLOR_AMBER;
        return COLOR_ROSE;
    }

    private static void drawRoundedCockpitBg(Canvas canvas, int width, int height, float corner) {
        RectF bgRect = new RectF(2f, 2f, width - 2f, height - 2f);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new RadialGradient(
                width * 0.5f,
                height * 0.35f,
                Math.max(width, height) * 0.72f,
                COLOR_DIAL_CENTER,
                COLOR_BG_OUTER,
                Shader.TileMode.CLAMP));
        canvas.drawRoundRect(bgRect, corner, corner, bg);

        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(3f);
        border.setColor(COLOR_BEZEL_DARK);
        canvas.drawRoundRect(bgRect, corner, corner, border);
    }

    private static void drawBezelAndFace(Canvas canvas, float cx, float cy, float radius) {
        // Metallic outer bezel using SweepGradient
        Paint bezel = new Paint(Paint.ANTI_ALIAS_FLAG);
        bezel.setShader(new SweepGradient(
                cx,
                cy,
                new int[] {COLOR_BEZEL_DARK, COLOR_BEZEL_LIGHT, COLOR_BEZEL_DARK, COLOR_BEZEL_LIGHT, COLOR_BEZEL_DARK},
                null));
        canvas.drawCircle(cx, cy, radius, bezel);

        // Dark radial dial face cavity
        Paint face = new Paint(Paint.ANTI_ALIAS_FLAG);
        face.setShader(new RadialGradient(
                cx,
                cy - radius * 0.18f,
                radius * 0.96f,
                COLOR_DIAL_CENTER,
                COLOR_DIAL_EDGE,
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 0.93f, face);
    }

    private static void drawSingleDial(
            Canvas canvas,
            float cx,
            float cy,
            float radius,
            @NonNull String microLabel,
            @NonNull String valueText,
            @NonNull String unitText,
            float ratio,
            @ColorInt int accentColor,
            boolean showDangerTail,
            boolean drawNeedle) {
        drawBezelAndFace(canvas, cx, cy, radius);

        float arcStroke = Math.max(7f, radius * 0.095f);
        float arcR = radius * 0.78f;
        RectF arcRect = new RectF(cx - arcR, cy - arcR, cx + arcR, cy + arcR);

        // Base arc track
        Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(arcStroke);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setColor(COLOR_TRACK);
        canvas.drawArc(arcRect, START_ANGLE, SWEEP_ANGLE, false, track);

        // Optional danger redline tail (20% end section)
        if (showDangerTail) {
            Paint danger = new Paint(Paint.ANTI_ALIAS_FLAG);
            danger.setStyle(Paint.Style.STROKE);
            danger.setStrokeWidth(arcStroke * 0.45f);
            danger.setStrokeCap(Paint.Cap.ROUND);
            danger.setColor(Color.argb(135, 244, 63, 94));
            canvas.drawArc(arcRect, START_ANGLE + SWEEP_ANGLE * 0.80f, SWEEP_ANGLE * 0.20f, false, danger);
        }

        // Progress glow halo + main accent arc
        float sweep = SWEEP_ANGLE * clamp01(ratio);
        if (sweep > 1f) {
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(arcStroke * 1.9f);
            glow.setStrokeCap(Paint.Cap.ROUND);
            glow.setColor(Color.argb(60, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
            canvas.drawArc(arcRect, START_ANGLE, sweep, false, glow);

            Paint active = new Paint(Paint.ANTI_ALIAS_FLAG);
            active.setStyle(Paint.Style.STROKE);
            active.setStrokeWidth(arcStroke);
            active.setStrokeCap(Paint.Cap.ROUND);
            active.setColor(accentColor);
            canvas.drawArc(arcRect, START_ANGLE, sweep, false, active);
        }

        // Dial ticks
        Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);
        int tickCount = 12;
        for (int i = 0; i <= tickCount; i++) {
            double rad = Math.toRadians(START_ANGLE + (SWEEP_ANGLE * i / tickCount));
            boolean major = (i % 3 == 0);
            float tIn = major ? radius * 0.59f : radius * 0.64f;
            float tOut = radius * 0.69f;
            tickPaint.setStrokeWidth(major ? 2.6f : 1.4f);
            tickPaint.setColor(major ? COLOR_TICK_MAJOR : COLOR_TICK);
            canvas.drawLine(
                    cx + (float) Math.cos(rad) * tIn,
                    cy + (float) Math.sin(rad) * tIn,
                    cx + (float) Math.cos(rad) * tOut,
                    cy + (float) Math.sin(rad) * tOut,
                    tickPaint);
        }

        // Subtle rim needle marker
        if (drawNeedle) {
            double nRad = Math.toRadians(START_ANGLE + sweep);
            Paint needle = new Paint(Paint.ANTI_ALIAS_FLAG);
            needle.setColor(COLOR_TEXT_MAIN);
            needle.setStrokeWidth(Math.max(3f, radius * 0.04f));
            needle.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(
                    cx + (float) Math.cos(nRad) * (radius * 0.62f),
                    cy + (float) Math.sin(nRad) * (radius * 0.62f),
                    cx + (float) Math.cos(nRad) * (radius * 0.85f),
                    cy + (float) Math.sin(nRad) * (radius * 0.85f),
                    needle);
        }

        // Micro label (top inside dial)
        Paint microPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        microPaint.setColor(COLOR_TEXT_MUTED);
        microPaint.setTextSize(Math.max(11f, radius * 0.135f));
        microPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        microPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(microLabel, cx, cy - radius * 0.27f, microPaint);

        // Main center readout
        Paint valPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        valPaint.setColor(COLOR_TEXT_MAIN);
        float baseValSize = radius * (valueText.length() >= 6 ? 0.28f : (valueText.length() >= 5 ? 0.34f : 0.42f));
        valPaint.setTextSize(Math.max(18f, baseValSize));
        valPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        valPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(valueText, cx, cy + radius * 0.13f, valPaint);

        // Unit / condition label (bottom inside dial)
        String trimmedUnit = unitText.length() > 14 ? unitText.substring(0, 14) : unitText;
        Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        unitPaint.setColor(accentColor);
        unitPaint.setTextSize(Math.max(10f, radius * 0.135f));
        unitPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        unitPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(trimmedUnit, cx, cy + radius * 0.40f, unitPaint);
    }

    private static void drawCardinal(
            Canvas canvas,
            float cx,
            float cy,
            float dist,
            float angleDeg,
            String text,
            @ColorInt int color,
            Paint paint) {
        double rad = Math.toRadians(angleDeg);
        paint.setColor(color);
        canvas.drawText(
                text,
                cx + (float) Math.cos(rad) * dist,
                cy + (float) Math.sin(rad) * dist + 7f,
                paint);
    }

    private static float clamp01(float v) {
        if (Float.isNaN(v)) return 0f;
        return Math.max(0f, Math.min(1f, v));
    }
}
