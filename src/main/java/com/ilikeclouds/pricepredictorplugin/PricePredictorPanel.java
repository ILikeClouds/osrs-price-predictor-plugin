package com.ilikeclouds.pricepredictorplugin;

import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sidebar panel for the OSRS Price Predictor plugin.
 *
 * Layout (top to bottom):
 *   ┌─────────────────────────────┐
 *   │  Search box + button        │
 *   ├─────────────────────────────┤
 *   │  Item name + trade price    │
 *   │  Model badge                │
 *   │  Recent accuracy line       │
 *   ├─────────────────────────────┤
 *   │  Chart: actual trade price, │
 *   │  past forecasts, and the    │
 *   │  next 7 days coloured by    │
 *   │  confidence                 │
 *   ├─────────────────────────────┤
 *   │  Day | Expected | Conf.     │
 *   │  (rows coloured likewise)   │
 *   │  Explanation                │
 *   ├─────────────────────────────┤
 *   │  Updated / stale note       │
 *   └─────────────────────────────┘
 */
public class PricePredictorPanel extends PluginPanel
{
    private static final NumberFormat GP_FORMAT = NumberFormat.getNumberInstance(Locale.US);
    private static final Color COLOR_STALE        = new Color(220, 50, 50);
    private static final Color COLOR_FLAT         = new Color(150, 150, 150);
    private static final Color COLOR_BADGE_GLOBAL = new Color(200, 120, 0);
    private static final Color COLOR_BADGE_NAIVE  = new Color(110, 110, 110);
    private static final Color COLOR_CONF_HIGH    = new Color(0, 200, 83);
    private static final Color COLOR_CONF_MEDIUM  = new Color(240, 180, 0);
    private static final Color COLOR_CONF_LOW     = new Color(230, 80, 60);
    private static final Color COLOR_ACTUAL       = new Color(225, 225, 225);
    private static final Color COLOR_PAST_FORECAST = new Color(90, 160, 255);
    private static final DateTimeFormatter DAY_FORMAT =
        DateTimeFormatter.ofPattern("EEE d", Locale.US);
    private static final DateTimeFormatter AXIS_FORMAT =
        DateTimeFormatter.ofPattern("MMM d", Locale.US);

    private final PricePredictorPlugin plugin;
    private final PricePredictorConfig config;

    // Search
    private JTextField searchField;
    private JButton    searchButton;

    // Header
    private JLabel itemNameLabel;
    private JLabel currentPriceLabel;
    private JLabel modelTierLabel;
    private JLabel metricsLabel;
    private JLabel statusLabel;

    // Chart + table
    private PriceChart        chart;
    private JScrollPane       tableScroll;
    private DefaultTableModel tableModel;
    private JTable            forecastTable;
    private JLabel            noteLabel;
    private String[]          rowDetails = new String[0];
    private double[]          rowConfidence = new double[0];

    // Footer
    private JLabel generatedLabel;

    public PricePredictorPanel(PricePredictorPlugin plugin, PricePredictorConfig config)
    {
        this.plugin = plugin;
        this.config = config;
        setLayout(new BorderLayout(0, 6));
        setBorder(new EmptyBorder(8, 8, 8, 8));
        setBackground(ColorScheme.DARK_GRAY_COLOR);

        add(buildSearchPanel(),  BorderLayout.NORTH);
        add(buildContentPanel(), BorderLayout.CENTER);
        add(buildFooterPanel(),  BorderLayout.SOUTH);

        showPlaceholder();
    }


    // ── Search panel ──────────────────────────────────────────────────────────

    private JPanel buildSearchPanel()
    {
        JPanel panel = new JPanel(new BorderLayout(4, 0));
        panel.setBackground(ColorScheme.DARK_GRAY_COLOR);
        panel.setBorder(new EmptyBorder(0, 0, 6, 0));

        searchField = new JTextField();
        searchField.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        searchField.setForeground(Color.WHITE);
        searchField.setCaretColor(Color.WHITE);
        searchField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(ColorScheme.MEDIUM_GRAY_COLOR),
            new EmptyBorder(4, 6, 4, 6)
        ));
        searchField.setToolTipText("Enter an item name, e.g. \"Dragon bones\"");
        searchField.addActionListener(e -> doSearch());  // Enter key triggers search

        searchButton = new JButton("Search");
        searchButton.setBackground(ColorScheme.BRAND_ORANGE);
        searchButton.setForeground(Color.WHITE);
        searchButton.setBorderPainted(false);
        searchButton.setFocusPainted(false);
        searchButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        searchButton.addActionListener(e -> doSearch());

        panel.add(searchField,  BorderLayout.CENTER);
        panel.add(searchButton, BorderLayout.EAST);
        return panel;
    }

    private void doSearch()
    {
        String query = searchField.getText().trim();
        if (!query.isEmpty())
        {
            plugin.searchByName(query);
        }
    }


    // ── Content panel ─────────────────────────────────────────────────────────

    private JPanel buildContentPanel()
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(ColorScheme.DARK_GRAY_COLOR);

        itemNameLabel = new JLabel("—");
        itemNameLabel.setFont(FontManager.getRunescapeBoldFont().deriveFont(14f));
        itemNameLabel.setForeground(Color.WHITE);
        itemNameLabel.setAlignmentX(LEFT_ALIGNMENT);

        currentPriceLabel = new JLabel(" ");
        currentPriceLabel.setFont(FontManager.getRunescapeFont());
        currentPriceLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        currentPriceLabel.setAlignmentX(LEFT_ALIGNMENT);

        modelTierLabel = new JLabel(" ");
        modelTierLabel.setFont(FontManager.getRunescapeSmallFont());
        modelTierLabel.setOpaque(true);
        modelTierLabel.setBorder(new EmptyBorder(2, 6, 2, 6));
        modelTierLabel.setAlignmentX(LEFT_ALIGNMENT);

        metricsLabel = new JLabel(" ");
        metricsLabel.setFont(FontManager.getRunescapeSmallFont());
        metricsLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        metricsLabel.setAlignmentX(LEFT_ALIGNMENT);

        statusLabel = new JLabel(" ");
        statusLabel.setFont(FontManager.getRunescapeFont());
        statusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        statusLabel.setAlignmentX(LEFT_ALIGNMENT);

        chart = new PriceChart();
        chart.setAlignmentX(LEFT_ALIGNMENT);
        chart.setMaximumSize(new Dimension(Integer.MAX_VALUE, PriceChart.HEIGHT));
        chart.setMinimumSize(new Dimension(0, PriceChart.HEIGHT));

        String[] columns = {"Day", "Expected price", "Conf."};
        tableModel = new DefaultTableModel(columns, 0)
        {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        forecastTable = new JTable(tableModel);
        forecastTable.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        forecastTable.setForeground(Color.WHITE);
        forecastTable.setGridColor(ColorScheme.MEDIUM_GRAY_COLOR);
        forecastTable.setRowHeight(22);
        forecastTable.setFont(FontManager.getRunescapeSmallFont());
        forecastTable.getTableHeader().setBackground(ColorScheme.DARK_GRAY_COLOR);
        forecastTable.getTableHeader().setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        forecastTable.getTableHeader().setFont(FontManager.getRunescapeSmallFont());
        forecastTable.setDefaultRenderer(Object.class, new ConfidenceRowRenderer());
        forecastTable.getTableHeader().setToolTipText(
            "Most likely trade price for each day, coloured by how often our forecasts landed on it");
        forecastTable.getColumnModel().getColumn(0).setPreferredWidth(44);
        forecastTable.getColumnModel().getColumn(1).setPreferredWidth(124);
        forecastTable.getColumnModel().getColumn(2).setPreferredWidth(36);

        tableScroll = new JScrollPane(forecastTable);
        tableScroll.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        tableScroll.setBorder(BorderFactory.createLineBorder(ColorScheme.MEDIUM_GRAY_COLOR));
        tableScroll.setAlignmentX(LEFT_ALIGNMENT);
        tableScroll.getViewport().setBackground(ColorScheme.DARKER_GRAY_COLOR);
        int tableHeight = forecastTable.getRowHeight() * 7 + 26;
        tableScroll.setPreferredSize(new Dimension(0, tableHeight));
        tableScroll.setMinimumSize(new Dimension(0, tableHeight));
        tableScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, tableHeight));
        tableScroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER);

        noteLabel = new JLabel(" ");
        noteLabel.setFont(FontManager.getRunescapeSmallFont());
        noteLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        noteLabel.setAlignmentX(LEFT_ALIGNMENT);

        panel.add(itemNameLabel);
        panel.add(Box.createVerticalStrut(2));
        panel.add(currentPriceLabel);
        panel.add(Box.createVerticalStrut(4));
        panel.add(modelTierLabel);
        panel.add(Box.createVerticalStrut(2));
        panel.add(metricsLabel);
        panel.add(Box.createVerticalStrut(4));
        panel.add(statusLabel);
        panel.add(Box.createVerticalStrut(4));
        panel.add(chart);
        panel.add(Box.createVerticalStrut(6));
        panel.add(tableScroll);
        panel.add(Box.createVerticalStrut(4));
        panel.add(noteLabel);

        return panel;
    }


    // ── Footer ────────────────────────────────────────────────────────────────

    private JPanel buildFooterPanel()
    {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(ColorScheme.DARK_GRAY_COLOR);
        panel.setBorder(new EmptyBorder(6, 0, 0, 0));

        generatedLabel = new JLabel(" ");
        generatedLabel.setFont(FontManager.getRunescapeSmallFont());
        generatedLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        panel.add(generatedLabel, BorderLayout.WEST);

        return panel;
    }


    // ── Public update methods (called from plugin on EDT) ─────────────────────

    public void showLoading()
    {
        SwingUtilities.invokeLater(() ->
        {
            statusLabel.setText("Loading...");
            statusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
            itemNameLabel.setText("—");
            currentPriceLabel.setText(" ");
            currentPriceLabel.setToolTipText(null);
            modelTierLabel.setText(" ");
            metricsLabel.setText(" ");
            metricsLabel.setToolTipText(null);
            generatedLabel.setText(" ");
            noteLabel.setText(" ");
            tableModel.setRowCount(0);
            chart.clear();
        });
    }

    public void showError(String message)
    {
        SwingUtilities.invokeLater(() ->
            statusLabel.setText("<html><font color='#DC3232'>" +
                message.replace("\n", "<br>") + "</font></html>")
        );
    }

    public void showPlaceholder()
    {
        SwingUtilities.invokeLater(() ->
        {
            statusLabel.setText("Search for an item above.");
            statusLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        });
    }

    public void onDataLoaded(PredictionData data)
    {
        SwingUtilities.invokeLater(() ->
        {
            statusLabel.setText(" ");
            itemNameLabel.setText(data.item_name);

            boolean trade = "trade".equalsIgnoreCase(data.price_type);
            String priceText = data.current_price > 0 ? formatGP(data.current_price) + " GP" : "—";
            currentPriceLabel.setText((trade ? "Trade: " : "Current: ") + priceText);
            currentPriceLabel.setToolTipText(trade && data.buy_price != null && data.sell_price != null
                ? "<html>Average trade prices on " + (data.price_date != null ? data.price_date : "the last day")
                    + "<br>Instant-buy: " + formatGP(data.buy_price)
                    + " GP<br>Instant-sell: " + formatGP(data.sell_price) + " GP"
                    + (data.daily_volume != null ? "<br>Typical volume: " + formatGP(data.daily_volume) + "/day" : "")
                    + "</html>"
                : null);

            String genAt = data.generated_at != null ? "Updated: " + data.generated_at.substring(0, 10) : "";
            generatedLabel.setText(genAt + (data.isStale() ? "  ⚠ Stale" : ""));
            generatedLabel.setForeground(data.isStale() ? COLOR_STALE : ColorScheme.LIGHT_GRAY_COLOR);

            boolean enough = !Boolean.TRUE.equals(data.insufficient_data)
                && data.forecast != null && !data.forecast.isEmpty();
            tableScroll.setVisible(enough);
            chart.setVisible(config.showSparkline() && (enough || hasHistory(data)));
            chart.setData(data);
            revalidate();

            if (!enough)
            {
                modelTierLabel.setText("Not enough data");
                modelTierLabel.setBackground(COLOR_BADGE_NAIVE);
                modelTierLabel.setForeground(Color.WHITE);
                modelTierLabel.setToolTipText(data.insufficient_reason);
                metricsLabel.setText(" ");
                tableModel.setRowCount(0);
                noteLabel.setText("<html><body style='width:165px'>This item trades too rarely to forecast "
                    + "reliably" + (data.insufficient_reason != null
                        ? " (" + data.insufficient_reason.toLowerCase() + ")" : "") + ".</body></html>");
                return;
            }

            boolean anyModel = data.forecast.stream().anyMatch(d -> "Global".equalsIgnoreCase(d.source));
            modelTierLabel.setText(anyModel ? "Model forecast" : "Flat forecast");
            modelTierLabel.setBackground(anyModel ? COLOR_BADGE_GLOBAL : COLOR_BADGE_NAIVE);
            modelTierLabel.setForeground(Color.WHITE);
            modelTierLabel.setToolTipText(anyModel
                ? "Shared model trained on every actively traded item. Days where it didn't beat "
                    + "\"price stays the same\" in testing use today's price instead."
                : "For this item, \"price stays the same\" landed on the actual price at least as often "
                    + "as the model in testing, so that's the forecast.");

            PredictionData.HorizonAccuracy d1 = dayOneAccuracy(data);
            if (config.showMetrics() && d1 != null && d1.hit_pct != null)
            {
                String txt = String.format(Locale.US, "Next-day hit rate: %.0f%%", d1.hit_pct);
                if (d1.live_n != null && d1.live_n >= 5 && d1.live_hit_pct != null)
                {
                    txt = String.format(Locale.US, "Next-day hit rate: %.0f%% (live, %d)",
                        d1.live_hit_pct, d1.live_n);
                }
                metricsLabel.setText(txt);
                metricsLabel.setToolTipText(String.format(Locale.US,
                    "<html>Over %s days of testing, the 1-day forecast landed within ±%.0f%% of the actual<br>"
                        + "trade price %.0f%% of the time (\"price stays the same\": %.0f%%).</html>",
                    d1.n != null ? String.valueOf(d1.n) : "recent", tolerance(data), d1.hit_pct,
                    d1.flat_hit_pct != null ? d1.flat_hit_pct : 0.0));
            }
            else
            {
                metricsLabel.setText(" ");
            }

            tableModel.setRowCount(0);
            rowDetails = new String[data.forecast.size()];
            rowConfidence = new double[data.forecast.size()];
            for (int i = 0; i < data.forecast.size(); i++)
            {
                PredictionData.ForecastDay day = data.forecast.get(i);
                double conf = day.confidence_pct != null ? day.confidence_pct : 0;
                rowConfidence[i] = conf;
                rowDetails[i] = buildRowTooltip(day, tolerance(data));
                tableModel.addRow(new Object[]{
                    formatDay(day.date),
                    formatGP(day.predicted_price),
                    day.confidence_pct != null ? String.format(Locale.US, "%.0f%%", conf) : "—"
                });
            }

            noteLabel.setText(String.format(Locale.US,
                "<html><body style='width:165px'>Expected price = the %s we think is most likely that day. "
                    + "Colour and Conf. = how often our forecast for that day landed within ±%.0f%% of the "
                    + "actual price recently: <font color='#00C853'>green</font> 70%%+, "
                    + "<font color='#F0B400'>yellow</font> 40–69%%, <font color='#E6503C'>red</font> below 40%%. "
                    + "Blue dots on the chart are past forecasts.</body></html>",
                trade ? "trade price" : "price", tolerance(data)));
        });
    }


    // ── Helpers ───────────────────────────────────────────────────────────────

    private static boolean hasHistory(PredictionData data)
    {
        return data.history != null && data.history.prices != null && !data.history.prices.isEmpty();
    }

    private static double tolerance(PredictionData data)
    {
        if (data.accuracy != null && data.accuracy.tolerance_pct != null) return data.accuracy.tolerance_pct;
        if (data.realized_accuracy != null && data.realized_accuracy.confidence_tolerance_pct != null)
        {
            return data.realized_accuracy.confidence_tolerance_pct;
        }
        return 2.0;
    }

    private static PredictionData.HorizonAccuracy dayOneAccuracy(PredictionData data)
    {
        if (data.accuracy == null || data.accuracy.per_horizon == null) return null;
        for (PredictionData.HorizonAccuracy h : data.accuracy.per_horizon)
        {
            if (h.horizon == 1) return h;
        }
        return null;
    }

    private static String formatGP(long value)
    {
        return GP_FORMAT.format(value);
    }

    /** "2026-12-04" → "Fri 4"; falls back to the raw string. */
    private static String formatDay(String isoDate)
    {
        try
        {
            return LocalDate.parse(isoDate).format(DAY_FORMAT);
        }
        catch (Exception e)
        {
            return isoDate;
        }
    }

    /** 950 → "950", 12,345 → "12.3K", 12,838,067 → "12.84M", 1.4B → "1.401B". */
    private static String formatShort(long value)
    {
        long v = Math.abs(value);
        String sign = value < 0 ? "-" : "";
        if (v < 10_000) return sign + GP_FORMAT.format(v);
        if (v < 1_000_000) return sign + String.format(Locale.US, "%.1fK", v / 1e3);
        if (v < 1_000_000_000) return sign + String.format(Locale.US, "%.2fM", v / 1e6);
        return sign + String.format(Locale.US, "%.3fB", v / 1e9);
    }

    private static String buildRowTooltip(PredictionData.ForecastDay day, double tolerance)
    {
        StringBuilder sb = new StringBuilder("<html>");
        sb.append(day.date).append("<br>Expected trade price: ").append(formatGP(day.predicted_price)).append(" GP")
          .append(" (").append(day.change_from_now >= 0 ? "+" : "").append(formatGP(day.change_from_now))
          .append(" vs. now)");
        if (day.confidence_pct != null)
        {
            sb.append(String.format(Locale.US, "<br>Confidence: %.0f%% (%s) — share of recent forecasts<br>"
                    + "for this day that landed within ±%.0f%% of the actual price", day.confidence_pct,
                day.confidence_label != null ? day.confidence_label : "", tolerance));
        }
        if (day.typical_error_gp != null)
        {
            sb.append("<br>Typical miss: ").append(formatGP(day.typical_error_gp)).append(" GP");
        }
        if (day.source != null)
        {
            sb.append("<br>Source: ").append("Global".equalsIgnoreCase(day.source)
                ? "model" : "price stays the same");
        }
        return sb.append("</html>").toString();
    }

    private static Color confidenceColor(double pct)
    {
        pct = Math.round(pct);                                          // match the % shown
        if (pct >= 70) return COLOR_CONF_HIGH;
        if (pct >= 40) return COLOR_CONF_MEDIUM;
        return COLOR_CONF_LOW;
    }


    // ── Chart: actual trade price, past forecasts, next 7 days ────────────────

    private static class PriceChart extends JPanel
    {
        static final int HEIGHT = 150;
        private static final int HISTORY_SHOWN = 45;     // days of actual prices drawn

        private final List<LocalDate> histDates = new ArrayList<>();
        private final List<Integer>   histPrices = new ArrayList<>();
        private final List<LocalDate> pastDates = new ArrayList<>();
        private final List<Integer>   pastPredicted = new ArrayList<>();
        private final List<LocalDate> fcDates = new ArrayList<>();
        private final List<Integer>   fcPrices = new ArrayList<>();
        private final List<Double>    fcConf = new ArrayList<>();

        PriceChart()
        {
            setBackground(ColorScheme.DARKER_GRAY_COLOR);
            setBorder(BorderFactory.createLineBorder(ColorScheme.MEDIUM_GRAY_COLOR));
            setPreferredSize(new Dimension(0, HEIGHT));
        }

        void clear()
        {
            histDates.clear(); histPrices.clear();
            pastDates.clear(); pastPredicted.clear();
            fcDates.clear(); fcPrices.clear(); fcConf.clear();
            repaint();
        }

        void setData(PredictionData d)
        {
            clear();
            if (d.history != null && d.history.prices != null && d.history.start != null)
            {
                try
                {
                    LocalDate start = LocalDate.parse(d.history.start);
                    int from = Math.max(0, d.history.prices.size() - HISTORY_SHOWN);
                    for (int i = from; i < d.history.prices.size(); i++)
                    {
                        histDates.add(start.plusDays(i));
                        histPrices.add(d.history.prices.get(i));
                    }
                }
                catch (Exception ignored)
                {
                    // malformed date: draw without history
                }
            }
            LocalDate firstShown = histDates.isEmpty() ? null : histDates.get(0);
            if (d.track_record != null)
            {
                for (PredictionData.TrackPoint t : d.track_record)
                {
                    try
                    {
                        LocalDate td = LocalDate.parse(t.date);
                        if (t.predicted != null && (firstShown == null || !td.isBefore(firstShown)))
                        {
                            pastDates.add(td);
                            pastPredicted.add(t.predicted);
                        }
                    }
                    catch (Exception ignored)
                    {
                        // skip bad point
                    }
                }
            }
            if (d.forecast != null)
            {
                for (PredictionData.ForecastDay f : d.forecast)
                {
                    try
                    {
                        fcDates.add(LocalDate.parse(f.date));
                        fcPrices.add(f.predicted_price);
                        fcConf.add(f.confidence_pct != null ? f.confidence_pct : 0.0);
                    }
                    catch (Exception ignored)
                    {
                        // skip bad day
                    }
                }
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g)
        {
            super.paintComponent(g);
            List<LocalDate> allDates = new ArrayList<>(histDates);
            allDates.addAll(fcDates);
            if (allDates.size() < 2) return;

            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setFont(FontManager.getRunescapeSmallFont());
            FontMetrics fm = g2.getFontMetrics();

            long lo = Long.MAX_VALUE, hi = Long.MIN_VALUE;
            for (Integer p : histPrices) if (p != null) { lo = Math.min(lo, p); hi = Math.max(hi, p); }
            for (Integer p : fcPrices) { lo = Math.min(lo, p); hi = Math.max(hi, p); }
            if (lo == Long.MAX_VALUE) { g2.dispose(); return; }
            long pad = Math.max(1, (hi - lo) / 10);
            lo -= pad; hi += pad;

            int left = 4, right = 8, top = 14, bottom = 16;
            int w = getWidth() - left - right, h = getHeight() - top - bottom;
            LocalDate d0 = allDates.get(0), d1 = allDates.get(allDates.size() - 1);
            final long fLo = lo, fHi = hi;
            // history gets the left 60% of the width, the forecast days the right 40%
            LocalDate split = histDates.isEmpty() ? d0 : histDates.get(histDates.size() - 1);
            double histSpan = Math.max(1, ChronoUnit.DAYS.between(d0, split));
            double fcSpan = Math.max(1, ChronoUnit.DAYS.between(split, d1));
            int splitX = left + (fcDates.isEmpty() ? w : (int) Math.round(w * 0.6));
            java.util.function.ToIntFunction<LocalDate> X = d -> {
                long days = ChronoUnit.DAYS.between(d0, d);
                if (!d.isAfter(split)) return left + (int) Math.round(days / histSpan * (splitX - left));
                return splitX + (int) Math.round(ChronoUnit.DAYS.between(split, d) / fcSpan * (left + w - splitX));
            };
            java.util.function.ToIntFunction<Long> Y = p -> top + h - (int) Math.round((p - fLo) * (double) h / Math.max(1, fHi - fLo));

            // "today" divider between history and forecast
            if (!histDates.isEmpty() && !fcDates.isEmpty())
            {
                int xt = X.applyAsInt(histDates.get(histDates.size() - 1));
                g2.setColor(ColorScheme.MEDIUM_GRAY_COLOR);
                g2.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f,
                    new float[]{3f, 3f}, 0f));
                g2.drawLine(xt, top, xt, top + h);
            }

            // actual trade price (gaps where the item didn't trade)
            g2.setColor(COLOR_ACTUAL);
            g2.setStroke(new BasicStroke(1.6f));
            Integer prevX = null, prevY = null, lastX = null, lastY = null;
            for (int i = 0; i < histDates.size(); i++)
            {
                Integer p = histPrices.get(i);
                if (p == null) { prevX = null; continue; }
                int x = X.applyAsInt(histDates.get(i)), y = Y.applyAsInt((long) p);
                if (prevX != null) g2.drawLine(prevX, prevY, x, y);
                prevX = x; prevY = y;
                lastX = x; lastY = y;                                   // last real trade, for the forecast link
            }

            // past 1-day forecasts: hollow blue dots, compare with the line
            g2.setColor(COLOR_PAST_FORECAST);
            g2.setStroke(new BasicStroke(1.2f));
            for (int i = 0; i < pastDates.size(); i++)
            {
                long pp = pastPredicted.get(i);
                if (pp < fLo || pp > fHi) continue;                     // don't let one odd forecast squash the chart
                int x = X.applyAsInt(pastDates.get(i)), y = Y.applyAsInt(pp);
                g2.drawOval(x - 2, y - 2, 4, 4);
            }

            // forecast: dashed line from the last actual price, dots coloured by confidence
            if (!fcDates.isEmpty())
            {
                int px = lastX != null ? lastX : X.applyAsInt(fcDates.get(0));
                int py = lastY != null ? lastY : Y.applyAsInt((long) fcPrices.get(0));
                g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f,
                    new float[]{4f, 3f}, 0f));
                g2.setColor(COLOR_FLAT);
                for (int i = 0; i < fcDates.size(); i++)
                {
                    int x = X.applyAsInt(fcDates.get(i)), y = Y.applyAsInt((long) fcPrices.get(i));
                    g2.drawLine(px, py, x, y);
                    px = x; py = y;
                }
                for (int i = 0; i < fcDates.size(); i++)
                {
                    int x = X.applyAsInt(fcDates.get(i)), y = Y.applyAsInt((long) fcPrices.get(i));
                    g2.setColor(confidenceColor(fcConf.get(i)));
                    g2.fillOval(x - 3, y - 3, 7, 7);
                }
            }

            // axis labels: price range top-left / bottom-left, first and last date
            g2.setColor(ColorScheme.LIGHT_GRAY_COLOR);
            g2.drawString(formatShort(fHi - pad), left + 2, top - 3);             // high, above the plot
            g2.drawString(formatShort(fLo + pad), left + 2, top + h - 2);         // low, inside bottom-left
            int dateY = top + h + fm.getAscent() + 1;
            g2.drawString(d0.format(AXIS_FORMAT), left + 2, dateY);
            String last = d1.format(AXIS_FORMAT);
            g2.drawString(last, getWidth() - right - fm.stringWidth(last), dateY);
            g2.dispose();
        }
    }


    // ── Table renderer: each row coloured by confidence ───────────────────────

    private class ConfidenceRowRenderer extends DefaultTableCellRenderer
    {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
            boolean isSelected, boolean hasFocus, int row, int col)
        {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, col);
            setBackground(row % 2 == 0 ? ColorScheme.DARKER_GRAY_COLOR : ColorScheme.DARK_GRAY_COLOR);
            setToolTipText(row < rowDetails.length ? rowDetails[row] : null);
            setForeground(row < rowConfidence.length ? confidenceColor(rowConfidence[row]) : Color.WHITE);
            setHorizontalAlignment(col == 0 ? LEFT : RIGHT);
            return this;
        }
    }
}
