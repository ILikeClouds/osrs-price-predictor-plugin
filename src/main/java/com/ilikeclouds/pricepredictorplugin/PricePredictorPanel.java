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
import java.util.Locale;

/**
 * Sidebar panel for the OSRS Price Predictor plugin.
 *
 * Layout (top to bottom):
 *   ┌─────────────────────────────┐
 *   │  Search box + button        │
 *   ├─────────────────────────────┤
 *   │  Item name + current price  │
 *   │  Model tier badge           │
 *   │  Metrics (MAE / R²)         │
 *   ├─────────────────────────────┤
 *   │  Sparkline + error band     │
 *   ├─────────────────────────────┤
 *   │  7-day forecast table       │
 *   │  (with per-day confidence)  │
 *   │  Confidence explanation     │
 *   ├─────────────────────────────┤
 *   │  Stale / generated-at note  │
 *   └─────────────────────────────┘
 */
public class PricePredictorPanel extends PluginPanel
{
    private static final NumberFormat GP_FORMAT = NumberFormat.getNumberInstance(Locale.US);
    private static final Color COLOR_GAIN         = new Color(0, 200, 83);
    private static final Color COLOR_LOSS         = new Color(220, 50, 50);
    private static final Color COLOR_FLAT         = new Color(150, 150, 150);
    private static final Color COLOR_BADGE_GLOBAL = new Color(200, 120, 0);
    private static final Color COLOR_BADGE_ITEM   = new Color(0, 140, 200);
    private static final Color COLOR_BADGE_NAIVE  = new Color(110, 110, 110);
    private static final Color COLOR_CONF_HIGH    = new Color(0, 200, 83);
    private static final Color COLOR_CONF_MEDIUM  = new Color(230, 170, 0);
    private static final Color COLOR_CONF_LOW     = new Color(150, 150, 150);
    private static final DateTimeFormatter DAY_FORMAT =
        DateTimeFormatter.ofPattern("EEE d", Locale.US);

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

    // Sparkline
    private SparklinePanel sparkline;
    private JScrollPane    tableScroll;

    // Forecast table
    private DefaultTableModel tableModel;
    private JTable            forecastTable;
    private JLabel            confidenceNoteLabel;
    // per-row hover text and direction (+1 up, -1 down, 0 flat), set on load
    private String[]          rowDetails = new String[0];
    private int[]             rowDirection = new int[0];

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

        sparkline = new SparklinePanel();
        sparkline.setAlignmentX(LEFT_ALIGNMENT);
        sparkline.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));

        String[] columns = {"Day", "Expected", "Likely range", "Conf."};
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
        forecastTable.setDefaultRenderer(Object.class, new ForecastCellRenderer());
        forecastTable.getTableHeader().setToolTipText(
            "Expected price, the range the real price landed in most of the time, and confidence");
        forecastTable.getColumnModel().getColumn(0).setPreferredWidth(40);
        forecastTable.getColumnModel().getColumn(1).setPreferredWidth(62);
        forecastTable.getColumnModel().getColumn(2).setPreferredWidth(84);
        forecastTable.getColumnModel().getColumn(3).setPreferredWidth(34);

        tableScroll = new JScrollPane(forecastTable);
        tableScroll.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        tableScroll.setBorder(BorderFactory.createLineBorder(ColorScheme.MEDIUM_GRAY_COLOR));
        tableScroll.setAlignmentX(LEFT_ALIGNMENT);
        tableScroll.getViewport().setBackground(ColorScheme.DARKER_GRAY_COLOR);
        // size to the 7 forecast rows + header instead of leaving an empty block
        int tableHeight = forecastTable.getRowHeight() * 7 + 26;
        tableScroll.setPreferredSize(new Dimension(0, tableHeight));
        tableScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, tableHeight));

        confidenceNoteLabel = new JLabel(" ");
        confidenceNoteLabel.setFont(FontManager.getRunescapeSmallFont());
        confidenceNoteLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
        confidenceNoteLabel.setAlignmentX(LEFT_ALIGNMENT);

        panel.add(itemNameLabel);
        panel.add(Box.createVerticalStrut(2));
        panel.add(currentPriceLabel);
        panel.add(Box.createVerticalStrut(4));
        panel.add(modelTierLabel);
        panel.add(Box.createVerticalStrut(2));
        panel.add(metricsLabel);
        panel.add(Box.createVerticalStrut(4));
        panel.add(statusLabel);
        panel.add(Box.createVerticalStrut(6));
        panel.add(sparkline);
        panel.add(Box.createVerticalStrut(6));
        panel.add(tableScroll);
        panel.add(Box.createVerticalStrut(4));
        panel.add(confidenceNoteLabel);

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
            modelTierLabel.setText(" ");
            metricsLabel.setText(" ");
            generatedLabel.setText(" ");
            confidenceNoteLabel.setText(" ");
            tableModel.setRowCount(0);
            sparkline.clear();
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
                ? "<html>Yesterday's average trade prices<br>Instant-buy: " + formatGP(data.buy_price)
                    + " GP<br>Instant-sell: " + formatGP(data.sell_price) + " GP"
                    + (data.daily_volume != null ? "<br>Typical volume: " + formatGP(data.daily_volume) + "/day" : "")
                    + "</html>"
                : null);

            boolean enough = !Boolean.TRUE.equals(data.insufficient_data);
            sparkline.setVisible(enough && config.showSparkline());
            tableScroll.setVisible(enough);
            revalidate();
            if (!enough)
            {
                modelTierLabel.setText("Not enough data");
                modelTierLabel.setBackground(COLOR_BADGE_NAIVE);
                modelTierLabel.setForeground(Color.WHITE);
                modelTierLabel.setToolTipText(data.insufficient_reason);
                metricsLabel.setText(" ");
                tableModel.setRowCount(0);
                sparkline.clear();
                confidenceNoteLabel.setText("<html><body style='width:165px'>This item trades too rarely "
                    + "to forecast reliably"
                    + (data.insufficient_reason != null ? " (" + data.insufficient_reason.toLowerCase() + ")" : "")
                    + ".</body></html>");
                generatedLabel.setText(data.generated_at != null
                    ? "Updated: " + data.generated_at.substring(0, 10) : " ");
                return;
            }

            String tier = data.model_tier == null ? "" : data.model_tier;
            if ("Naive".equalsIgnoreCase(tier))
            {
                modelTierLabel.setText("Flat forecast (baseline)");
                modelTierLabel.setBackground(COLOR_BADGE_NAIVE);
                modelTierLabel.setToolTipText("In backtesting, no model predicted this item better "
                    + "than assuming today's price holds, so the forecast is today's price.");
            }
            else if ("Global".equalsIgnoreCase(tier))
            {
                modelTierLabel.setText("Global model");
                modelTierLabel.setBackground(COLOR_BADGE_GLOBAL);
                modelTierLabel.setToolTipText("Shared model trained on every actively traded item, "
                    + "recent days weighted most.");
            }
            else
            {
                modelTierLabel.setText("Item-specific model");
                modelTierLabel.setBackground(COLOR_BADGE_ITEM);
                modelTierLabel.setToolTipText("Trained on " + data.regime_days
                    + " days of this item's history, recent days weighted most.");
            }
            modelTierLabel.setForeground(Color.WHITE);

            PredictionData.Accuracy acc = data.realized_accuracy;
            if (config.showMetrics() && acc != null && acc.mape_pct != null)
            {
                String base = acc.baseline_mape_pct != null
                    ? String.format("%.2f%%", acc.baseline_mape_pct) : "N/A";
                String dir = acc.directional_pct != null
                    ? String.format("  |  Dir: %.0f%%", acc.directional_pct) : "";
                metricsLabel.setText(String.format("Error: %.2f%% (flat: %s)", acc.mape_pct, base) + dir);
                metricsLabel.setToolTipText("Average error over a " + acc.eval_window_days
                    + "-day walk-forward backtest, vs. assuming the price stays flat.");
            }

            if (config.showSparkline() && data.forecast != null)
            {
                int n = data.forecast.size() + 1;
                int[] prices = new int[n];
                int[] lows   = new int[n];
                int[] highs  = new int[n];
                double[] conf = new double[n];
                prices[0] = lows[0] = highs[0] = data.current_price;
                conf[0] = 100;
                for (int i = 0; i < data.forecast.size(); i++)
                {
                    PredictionData.ForecastDay day = data.forecast.get(i);
                    prices[i + 1] = day.predicted_price;
                    lows[i + 1]   = day.range_low  != null ? day.range_low  : day.predicted_price;
                    highs[i + 1]  = day.range_high != null ? day.range_high : day.predicted_price;
                    conf[i + 1]   = day.confidence_pct != null ? day.confidence_pct : 100;
                }
                sparkline.setData(prices, lows, highs, conf);
            }

            tableModel.setRowCount(0);
            if (data.forecast != null)
            {
                rowDetails = new String[data.forecast.size()];
                rowDirection = new int[data.forecast.size()];
                for (int i = 0; i < data.forecast.size(); i++)
                {
                    PredictionData.ForecastDay day = data.forecast.get(i);
                    String changeStr = (day.change_from_now >= 0 ? "+" : "")
                        + formatGP(day.change_from_now);
                    String confStr = day.confidence_pct != null
                        ? String.format("%.0f%%", day.confidence_pct) : "—";
                    String rangeStr = day.range_low != null && day.range_high != null
                        ? formatShort(day.range_low) + "–" + formatShort(day.range_high) : "—";
                    rowDirection[i] = Integer.signum(day.change_from_now);
                    rowDetails[i] = buildRowTooltip(day, changeStr);
                    tableModel.addRow(new Object[]{
                        formatDay(day.date),
                        formatShort(day.predicted_price),
                        rangeStr,
                        confStr
                    });
                }
            }

            double tol = acc != null && acc.confidence_tolerance_pct != null
                ? acc.confidence_tolerance_pct : 2.0;
            int coverage = 80;
            if (data.forecast != null && !data.forecast.isEmpty()
                && data.forecast.get(0).range_coverage_pct != null)
            {
                coverage = data.forecast.get(0).range_coverage_pct;
            }
            int months = acc != null && acc.eval_window_days != null
                ? Math.max(1, Math.round(acc.eval_window_days / 30.4f)) : 12;
            confidenceNoteLabel.setText(String.format(
                "<html><body style='width:165px'>Likely range = where the real %s landed %d%% of the time vs. "
                + "our expected price over the last %d months. Conf. = how often it landed within "
                + "±%.0f%%. Later days are less certain — a rough guide, not a promise.</html>",
                trade ? "trade price" : "price", coverage, months, tol));

            String genAt = data.generated_at != null
                ? "Updated: " + data.generated_at.substring(0, 10) : "";
            String staleWarning = data.isStale() ? "  ⚠ Stale" : "";
            generatedLabel.setText(genAt + staleWarning);
            generatedLabel.setForeground(data.isStale() ? COLOR_LOSS : ColorScheme.LIGHT_GRAY_COLOR);
        });
    }


    // ── Helpers ───────────────────────────────────────────────────────────────

    private static String formatGP(int value)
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
    private static String formatShort(int value)
    {
        long v = Math.abs((long) value);
        String sign = value < 0 ? "-" : "";
        if (v < 10_000) return sign + GP_FORMAT.format(v);
        if (v < 1_000_000) return sign + String.format(Locale.US, "%.1fK", v / 1e3);
        if (v < 1_000_000_000) return sign + String.format(Locale.US, "%.2fM", v / 1e6);
        return sign + String.format(Locale.US, "%.3fB", v / 1e9);
    }

    private static String buildRowTooltip(PredictionData.ForecastDay day, String changeStr)
    {
        StringBuilder sb = new StringBuilder("<html>");
        sb.append(day.date).append("<br>Expected: ").append(formatGP(day.predicted_price))
          .append(" GP (").append(changeStr).append(")");
        if (day.range_low != null && day.range_high != null)
        {
            sb.append("<br>Likely range: ").append(formatGP(day.range_low)).append(" – ")
              .append(formatGP(day.range_high)).append(" GP");
            if (day.range_coverage_pct != null)
            {
                sb.append(" (held the real price ").append(day.range_coverage_pct)
                  .append("% of the time)");
            }
        }
        if (day.typical_error_gp != null)
        {
            sb.append("<br>Typical miss: ±").append(formatGP(day.typical_error_gp)).append(" GP");
            if (day.typical_error_pct != null)
            {
                sb.append(String.format(Locale.US, " (%.1f%%)", day.typical_error_pct));
            }
        }
        if (day.confidence_pct != null)
        {
            sb.append(String.format(Locale.US, "<br>Confidence: %.0f%% (%s)", day.confidence_pct,
                day.confidence_label != null ? day.confidence_label : ""));
        }
        if (day.source != null)
        {
            sb.append("<br>Source: ").append(day.source);
        }
        return sb.append("</html>").toString();
    }

    private static Color confidenceColor(double pct)
    {
        if (pct >= 70) return COLOR_CONF_HIGH;
        if (pct >= 40) return COLOR_CONF_MEDIUM;
        return COLOR_CONF_LOW;
    }


    // ── Sparkline inner panel ─────────────────────────────────────────────────

    private static class SparklinePanel extends JPanel
    {
        private int[] prices = new int[0];
        private int[] lows   = new int[0];
        private int[] highs  = new int[0];
        private double[] conf = new double[0];

        SparklinePanel()
        {
            setBackground(ColorScheme.DARKER_GRAY_COLOR);
            setBorder(BorderFactory.createLineBorder(ColorScheme.MEDIUM_GRAY_COLOR));
            setPreferredSize(new Dimension(0, 75));
        }

        void setData(int[] prices, int[] lows, int[] highs, double[] conf)
        {
            this.prices = prices;
            this.lows   = lows;
            this.highs  = highs;
            this.conf   = conf;
            repaint();
        }

        void clear()
        {
            this.prices = new int[0];
            this.lows   = new int[0];
            this.highs  = new int[0];
            this.conf   = new double[0];
            repaint();
        }

        private static int toY(long price, long min, double range, int pad, int h)
        {
            return pad + h - (int) Math.round((price - min) * h / range);
        }

        /** Line/dot colour faded toward the background as confidence drops. */
        private Color faded(Color c, int i)
        {
            double pct = i < conf.length ? conf[i] : 100;
            int alpha = (int) Math.round(255 * Math.max(0.25, Math.min(1.0, pct / 100.0)));
            return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
        }

        @Override
        protected void paintComponent(Graphics g)
        {
            super.paintComponent(g);
            if (prices == null || prices.length < 2) return;

            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                                RenderingHints.VALUE_ANTIALIAS_ON);

            int pad = 6;
            int w = getWidth()  - pad * 2;
            int h = getHeight() - pad * 2;

            int n = prices.length;
            boolean hasBand = lows.length == n && highs.length == n;
            long min = prices[0], max = prices[0];
            for (int i = 0; i < n; i++)
            {
                min = Math.min(min, hasBand ? lows[i]  : prices[i]);
                max = Math.max(max, hasBand ? highs[i] : prices[i]);
            }
            double range = Math.max(max - min, 1);

            int[] xs = new int[n];
            int[] ys = new int[n];
            for (int i = 0; i < n; i++)
            {
                xs[i] = pad + (i * w / (n - 1));
                ys[i] = toY(prices[i], min, range, pad, h);
            }

            // Shaded error-margin band: where the real price landed most of the time
            if (hasBand)
            {
                int[] polyX = new int[n * 2];
                int[] polyY = new int[n * 2];
                for (int i = 0; i < n; i++)
                {
                    polyX[i] = xs[i];
                    polyY[i] = toY(highs[i], min, range, pad, h);
                    polyX[n * 2 - 1 - i] = xs[i];
                    polyY[n * 2 - 1 - i] = toY(lows[i], min, range, pad, h);
                }
                g2.setColor(new Color(0, 100, 200, 55));
                g2.fillPolygon(polyX, polyY, n * 2);
            }

            boolean trendingUp = prices[n - 1] >= prices[0];
            Color lineColor = trendingUp ? COLOR_GAIN : COLOR_LOSS;
            BasicStroke solid  = new BasicStroke(1.8f);
            BasicStroke dashed = new BasicStroke(1.8f, BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_ROUND, 10f, new float[]{4f, 4f}, 0f);
            for (int i = 0; i < n - 1; i++)
            {
                // low-confidence days are drawn dashed and faded
                boolean low = i + 1 < conf.length && conf[i + 1] < 40;
                g2.setStroke(low ? dashed : solid);
                g2.setColor(faded(lineColor, i + 1));
                g2.drawLine(xs[i], ys[i], xs[i + 1], ys[i + 1]);
            }

            for (int i = 0; i < n; i++)
            {
                g2.setColor(i == 0 ? Color.WHITE : faded(lineColor, i));
                g2.fillOval(xs[i] - 3, ys[i] - 3, 6, 6);
            }

            g2.dispose();
        }
    }


    // ── Cell renderer: price coloured by direction, confidence by level ───────

    private class ForecastCellRenderer extends DefaultTableCellRenderer
    {
        @Override
        public Component getTableCellRendererComponent(
            JTable table, Object value, boolean isSelected,
            boolean hasFocus, int row, int col)
        {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, col);
            setBackground(row % 2 == 0
                ? ColorScheme.DARKER_GRAY_COLOR
                : ColorScheme.DARK_GRAY_COLOR);

            setToolTipText(row < rowDetails.length ? rowDetails[row] : null);
            if (col == 1)
            {
                int dir = row < rowDirection.length ? rowDirection[row] : 0;
                setForeground(dir > 0 ? COLOR_GAIN : dir < 0 ? COLOR_LOSS : Color.WHITE);
            }
            else if (col == 2)
            {
                setForeground(ColorScheme.LIGHT_GRAY_COLOR);
            }
            else if (col == 3 && value != null)
            {
                String text = value.toString().replace("%", "").trim();
                try
                {
                    double pct = Double.parseDouble(text);
                    setForeground(confidenceColor(pct));
                }
                catch (NumberFormatException e)
                {
                    setForeground(COLOR_FLAT);
                }
            }
            else
            {
                setForeground(Color.WHITE);
            }
            return this;
        }
    }
}
