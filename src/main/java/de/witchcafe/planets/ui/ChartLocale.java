package de.witchcafe.planets.ui;

import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.axis.ValueAxis;

import de.witchcafe.i18n.Texts;

/** The numbers on the axes of a chart in the language of the UI: JFreeChart takes the locale of the server. */
final class ChartLocale {

	private ChartLocale() {
	}

	static JFreeChart apply(JFreeChart chart) {
		apply(chart.getXYPlot().getDomainAxis());
		apply(chart.getXYPlot().getRangeAxis());
		return chart;
	}

	private static void apply(ValueAxis axis) {
		if (axis instanceof NumberAxis numbers) {
			numbers.setStandardTickUnits(NumberAxis.createStandardTickUnits(Texts.locale()));
		}
	}
}
