package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.util.List;
import java.util.SortedMap;

import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.annotations.XYTextAnnotation;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.chart.ui.TextAnchor;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.jfree.svg.SVGGraphics2D;
import org.jfree.svg.ViewBox;

import de.witchcafe.planets.SlotOccupancy;
import de.witchcafe.planets.SlotSeries;

/**
 * Line chart with one line per slot. Where somebody takes over a slot there is a dot with the name,
 * while nobody plays it the line is dashed.
 */
final class SlotChart {

	private static final int WIDTH = 1200;
	private static final int HEIGHT = 600;
	private static final Shape DOT = new Ellipse2D.Double(-5, -5, 10, 10);

	/** stays may be empty if the players are not known */
	record Line(String label, List<SlotOccupancy> stays, SortedMap<Integer, Double> values) {

		static Line of(SlotSeries series) {
			String players = SlotOccupancy.describe(series.stays());
			return new Line(t("chart.slotLine", series.slot(), PlayerMatrixPanel.race(series.raceid()),
					players.isEmpty() ? t("common.vacant") : players), series.stays(), series.values());
		}

		private int turn(int item) {
			return values.keySet().stream().skip(item).findFirst().orElseThrow();
		}

		boolean vacant(int item) {
			return !stays.isEmpty() && SlotOccupancy.reported(stays, turn(item)).isEmpty();
		}

		/** the player whose first score this is after somebody else had the slot, or null */
		SlotOccupancy takeover(int item) {
			SlotOccupancy now = stays.isEmpty() || item == 0 ? null : SlotOccupancy.reported(stays, turn(item)).orElse(null);
			return now == null || now.equals(SlotOccupancy.reported(stays, turn(item - 1)).orElse(null)) || turn(item) <= 2 ? null : now;
		}
	}

	private SlotChart() {
	}

	static String legend() {
		return t("chart.legend");
	}

	/** @param highlight draws the first line thicker */
	static String createSvg(String title, String valueLabel, List<Line> lines, boolean highlight) {
		XYSeriesCollection dataset = new XYSeriesCollection();
		lines.forEach(line -> {
			XYSeries series = new XYSeries(line.label());
			line.values().forEach(series::add);
			dataset.addSeries(series);
		});
		JFreeChart chart = ChartFactory.createXYLineChart(title, t("common.turn"), valueLabel, dataset);
		XYLineAndShapeRenderer renderer = new XYLineAndShapeRenderer(true, true) {
			@Override
			public Stroke getItemStroke(int row, int item) {
				float width = highlight && row == 0 ? 4f : 1.8f;
				return lines.get(row).vacant(item)
						? new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[] { 5f, 5f }, 0f)
						: new BasicStroke(width);
			}

			@Override
			public boolean getItemShapeVisible(int row, int item) {
				return lines.get(row).takeover(item) != null;
			}
		};
		chart.getXYPlot().setRenderer(renderer);
		for (int row = 0; row < lines.size(); row++) {
			renderer.setSeriesShape(row, DOT);
			renderer.setSeriesPaint(row, chart.getXYPlot().getDrawingSupplier().getNextPaint());
			Line line = lines.get(row);
			int item = 0;
			for (var point : line.values().entrySet()) {
				SlotOccupancy player = line.takeover(item++);
				if (player != null) {
					XYTextAnnotation name = new XYTextAnnotation(" " + player.username() + " ", point.getKey(), point.getValue());
					name.setTextAnchor(TextAnchor.BOTTOM_LEFT);
					name.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
					name.setPaint(java.awt.Color.BLACK);
					renderer.addAnnotation(name);
				}
			}
		}
		SVGGraphics2D g2 = new SVGGraphics2D(WIDTH, HEIGHT);
		ChartLocale.apply(chart);
		chart.draw(g2, new Rectangle(WIDTH, HEIGHT));
		return String.format("<div class=\"chart\" style=\"width:100%%;max-width:%dpx\">%s</div>", WIDTH,
				g2.getSVGElement(null, false, new ViewBox(0, 0, WIDTH, HEIGHT), null, null));
	}
}
