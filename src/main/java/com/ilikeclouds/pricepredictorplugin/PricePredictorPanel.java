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
 *   │  Sparkline chart            │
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

    // Forecast table
    private DefaultTableModel tableModel;
    private JTable            forecastTable;
    private JLabel            confidenceNoteLabel;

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

        String[] columns = {"Day", "Price (GP)", "Change", "Conf."};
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
        forecastTable.setDefaultRenderer(Object.class, new ChangeColorRenderer());
        forecastTable.getTableHeader().setToolTipText(
            "Conf. = how often this day's forecast was close to the real price in backtesting");
        forecastTable.getColumnModel().getColumn(0).setPreferredWidth(42);
        forecastTable.getColumnModel().getColumn(1).setPreferredWidth(78);
        forecastTable.getColumnModel().getColumn(2).setPreferredWidth(60);
        forecastTable.getColumnModel().getColumn(3).setPreferredWidth(38);

        JScrollPane tableScroll = new JScrollPane(forecastTable);
        tableScroll.setBackground(ColorScheme.DARKER_GRAY_COLOR);
        tableScroll.setBorder(BorderFactory.createLineBorder(ColorScheme.MEDIUM_GRAY_COLOR));
        tableScroll.setAlignmentX(LEFT_ALIGNMENT);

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
            currentPriceLabel.setText("Current: " + formatGP(data.current_price) + " GP");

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
                modelTierLabel.setToolTipText("Cross-item model, trained on all tracked items.");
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
                int[] prices = new int[data.forecast.size() + 1];
                double[] conf = new double[data.forecast.size() + 1];
                prices[0] = data.current_price;
                conf[0] = 100;
                for (int i = 0; i < data.forecast.size(); i++)
                {
                    PredictionData.ForecastDay day = data.forecast.get(i);
                    prices[i + 1] = day.predicted_price;
                    conf[i + 1] = day.confidence_pct != null ? day.confidence_pct : 100;
                }
                sparkline.setData(prices, conf);
            }

            tableModel.setRowCount(0);
            if (data.forecast != null)
            {
                for (PredictionData.ForecastDay day : data.forecast)
                {
                    String changeStr = (day.change_from_now >= 0 ? "+" : "")
                        + formatGP(day.change_from_now);
                    String confStr = day.confidence_pct != null
                        ? String.format("%.0f%%", day.confidence_pct) : "—";
                    tableModel.addRow(new Object[]{
                        formatDay(day.date),
                        formatGP(day.predicted_price),
                        changeStr + " GP",
                        confStr
                    });
                }
            }

            double tol = acc != null && acc.confidence_tolerance_pct != null
                ? acc.confidence_tolerance_pct : 2.0;
            int months = acc != null && acc.eval_window_days != null
                ? Math.max(1, Math.round(acc.eval_window_days / 30.4f)) : 12;
            confidenceNoteLabel.setText(String.format(
                "<html>Conf. = how often this day's forecast landed within ±%.0f%% of the "
                + "real price over the last %d months. Later days are less certain — "
                + "treat them as a rough guide, not a promise.</html>", tol, months));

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
        private double[] conf = new double[0];

        SparklinePanel()
        {
            setBackground(ColorScheme.DARKER_GRAY_COLOR);
            setBorder(BorderFactory.createLineBorder(ColorScheme.MEDIUM_GRAY_COLOR));
            setPreferredSize(new Dimension(0, 75));
        }

        void setData(int[] prices, double[] conf)
        {
            this.prices = prices;
            this.conf = conf;
            repaint();
        }

        void clear()
        {
            this.prices = new int[0];
            this.conf = new double[0];
            repaint();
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

            int min = prices[0], max = prices[0];
            for (int p : prices) { min = Math.min(min, p); max = Math.max(max, p); }
            int range = Math.max(max - min, 1);

            int n = prices.length;
            int[] xs = new int[n];
            int[] ys = new int[n];
            for (int i = 0; i < n; i++)
            {
                xs[i] = pad + (i * w / (n - 1));
                ys[i] = pad + h - (int) ((prices[i] - min) * (double) h / range);
            }

            // Filled area under the line
            int[] polyX = new int[n + 2];
            int[] polyY = new int[n + 2];
            System.arraycopy(xs, 0, polyX, 0, n);
            System.arraycopy(ys, 0, polyY, 0, n);
            polyX[n] = xs[n - 1]; polyY[n] = pad + h;
            polyX[n + 1] = xs[0]; polyY[n + 1] = pad + h;
            g2.setColor(new Color(0, 100, 200, 40));
            g2.fillPolygon(polyX, polyY, n + 2);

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


    // ── Cell renderer that colours the Change column ──────────────────────────

    private static class ChangeColorRenderer extends DefaultTableCellRenderer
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

            setToolTipText(null);
            if (col == 2 && value != null)
            {
                String text = value.toString();
                if      (text.startsWith("+")) setForeground(COLOR_GAIN);
                else if (text.startsWith("-")) setForeground(COLOR_LOSS);
                else                           setForeground(COLOR_FLAT);
            }
            else if (col == 3 && value != null)
            {
                String text = value.toString().replace("%", "").trim();
                try
                {
                    double pct = Double.parseDouble(text);
                    setForeground(confidenceColor(pct));
                    setToolTipText(String.format("Within ±2%% of the real price %.0f%% of the time "
                        + "in backtesting (%s confidence)", pct,
                        pct >= 70 ? "high" : pct >= 40 ? "medium" : "low"));
                }
                catch (NumberFormatException e)
                {
                    setForeground(COLOR_FLAT);
                    setToolTipText(null);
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
