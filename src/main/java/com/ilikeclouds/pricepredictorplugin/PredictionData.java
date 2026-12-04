package com.ilikeclouds.pricepredictorplugin;

import java.util.List;

/**
 * Mirrors the JSON structure written by trade_model.py (one file per item).
 * Gson populates this automatically when we parse the API response.
 */
public class PredictionData
{
    public int     item_id;
    public String  item_name;
    public String  generated_at;
    public String  stale_after;
    public int     regime_days;
    public String  model_tier;
    public int     current_price;
    /** "trade" = real GE trade price (mid of instant-buy and instant-sell). */
    public String  price_type;
    public String  price_date;
    public Integer buy_price;
    public Integer sell_price;
    public Integer daily_volume;
    /** True when the item trades too rarely to forecast; forecast is then empty. */
    public Boolean insufficient_data;
    public String  insufficient_reason;
    public List<ForecastDay> forecast;
    /** Recent actual daily trade prices, for the chart. */
    public History history;
    /** Past 1-day forecasts next to the trade price that actually happened. */
    public List<TrackPoint> track_record;
    public AccuracyInfo accuracy;
    /** Older summary block; kept so older JSON still loads. */
    public Accuracy realized_accuracy;

    /** One forecast day: the single most likely trade price and how often such forecasts were right. */
    public static class ForecastDay
    {
        public String date;
        public int    predicted_price;
        public int    change_from_now;
        public String source;
        /** How often this day's forecast landed on the actual trade price (within tolerance). */
        public Double confidence_pct;
        /** "High" / "Medium" / "Low". */
        public String confidence_label;
        /** Median miss between forecast and actual price. */
        public Integer typical_error_gp;
        public Double  typical_error_pct;
    }

    public static class History
    {
        /** Date of the first price, yyyy-MM-dd; one price per day after that (null = no trades). */
        public String start;
        public List<Integer> prices;
    }

    public static class TrackPoint
    {
        public String  date;
        public Integer predicted;
        public Integer actual;
        /** "backtest" (out-of-sample re-run) or "live" (forecast published at the time). */
        public String  kind;
    }

    public static class AccuracyInfo
    {
        public String  window_start;
        public String  window_end;
        /** A forecast counts as a hit if within this % of the actual trade price. */
        public Double  tolerance_pct;
        public List<HorizonAccuracy> per_horizon;
    }

    public static class HorizonAccuracy
    {
        public int     horizon;
        public String  source;
        public Double  hit_pct;
        public Double  flat_hit_pct;
        public Double  confidence_pct;
        public Integer n;
        public Integer live_n;
        public Double  live_hit_pct;
    }

    public static class Accuracy
    {
        public Integer eval_window_days;
        public Double  mape_pct;
        public Double  baseline_mape_pct;
        public Double  directional_pct;
        public Boolean beats_baseline;
        public Double  confidence_tolerance_pct;
    }

    /** True if the data is older than stale_after (i.e. the nightly job hasn't run yet). */
    public boolean isStale()
    {
        if (stale_after == null) return false;
        try
        {
            java.time.Instant staleInstant = java.time.Instant.parse(stale_after);
            return java.time.Instant.now().isAfter(staleInstant);
        }
        catch (Exception e)
        {
            return false;
        }
    }
}
