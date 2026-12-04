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
    public String  regime_start;
    public int     regime_days;
    public String  model_tier;
    public int     current_price;
    /** "trade" = real GE trade price (mid of instant-buy and instant-sell). */
    public String  price_type;
    public Integer buy_price;
    public Integer sell_price;
    public Integer daily_volume;
    /** True when the item trades too rarely to forecast; forecast is then empty. */
    public Boolean insufficient_data;
    public String  insufficient_reason;
    public List<ForecastDay> forecast;
    public Accuracy realized_accuracy;

    /** One row in the 7-day forecast table. */
    public static class ForecastDay
    {
        public String date;
        public int    predicted_price;
        public int    change_from_now;
        public String source;
        /** % of backtest forecasts for this day that landed within ±tolerance of the real price. */
        public Double confidence_pct;
        /** "High" / "Medium" / "Low". */
        public String confidence_label;
        /** Error margin: range that held the real price range_coverage_pct% of the time in backtesting. */
        public Integer range_low;
        public Integer range_high;
        public Integer range_coverage_pct;
        /** Median miss between expected and actual price in backtesting. */
        public Integer typical_error_gp;
        public Double  typical_error_pct;
    }

    /** Walk-forward backtest scores published with each forecast. */
    public static class Accuracy
    {
        public Integer eval_window_days;
        public Double  mape_pct;
        public Double  baseline_mape_pct;
        public Double  directional_pct;
        public Boolean beats_baseline;
        /** Tolerance used for the confidence scores, e.g. 2.0 for ±2%. */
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
