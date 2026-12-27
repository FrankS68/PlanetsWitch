package de.witchcafe.planets.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.Texts;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;

import de.witchcafe.base.ui.component.NarrowScreen;
import de.witchcafe.planets.Event;

/** The events of one game, newest first. Used by {@link GameEventsView} and as tab of {@link GameDetailsPanel}. */
class EventGrid extends Grid<Event> {

	/** the api sends only numbers, the meaning is taken from the descriptions */
	private static final Map<Integer, String> TYPES = Map.of(1, "events.type.created", 2, "events.type.started",
			3, "events.type.joined", 4, "events.type.alliance", 5, "events.type.countdown", 6, "events.type.victory",
			7, "events.type.eliminated", 8, "events.type.resigned", 10, "events.type.dropped", 11, "events.type.startOver");
	/** names of winners are written like @captain+ray */
	private static final Pattern MENTION = Pattern.compile("(?<!\\S)@(\\S+)");

	private final DateTimeFormatter dateFormat = Texts.dateTime();

	EventGrid(List<Event> events) {
		addColumn(Event::getTurn).setKey("turn").setHeader(t("common.turn")).setSortable(true).setAutoWidth(true).setFlexGrow(0);
		addColumn(event -> type(event.getEventtype())).setKey("type").setHeader(t("events.type")).setSortable(true).setAutoWidth(true).setFlexGrow(0);
		// before slot and date: the tab is often narrow, what is cut off should matter least
		addColumn(event -> description(event.getDescription())).setKey("description").setHeader(t("events.event")).setFlexGrow(1);
		addColumn(event -> event.getSlot() == 0 ? "" : String.valueOf(event.getSlot())).setKey("slot").setHeader(t("common.slot"))
				.setComparator(Comparator.comparingInt(Event::getSlot)).setAutoWidth(true).setFlexGrow(0);
		addColumn(event -> date(event.getDateadded())).setKey("date").setHeader(t("common.date")).setAutoWidth(true).setFlexGrow(0)
				.setComparator(Comparator.comparing(Event::getDateadded, Comparator.nullsFirst(Comparator.naturalOrder())));
		NarrowScreen.hideColumns(this, List.of(getColumnByKey("date"), getColumnByKey("slot")));
		NarrowScreen.observe(this, narrow -> getColumnByKey("description").setWidth(narrow ? "10rem" : "18rem"));
		addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
		setAllRowsVisible(true);
		setItems(events);
	}

	static String type(int eventtype) {
		return TYPES.containsKey(eventtype) ? t(TYPES.get(eventtype)) : t("events.type.other", eventtype);
	}

	static String description(String text) {
		return MENTION.matcher(text).replaceAll(match -> match.group(1).replace('+', ' ').replace("$", "\\$"));
	}

	private String date(Date date) {
		return date == null ? "" : dateFormat.format(date.toInstant());
	}
}
