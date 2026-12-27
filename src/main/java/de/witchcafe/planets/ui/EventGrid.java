package de.witchcafe.planets.ui;

import java.time.ZoneId;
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
	private static final Map<Integer, String> TYPES = Map.of(1, "Spiel erstellt", 2, "Spielstart", 3, "Beitritt", 4, "Bündnis",
			5, "Sieg-Countdown", 6, "Sieg", 7, "Ausgeschieden", 8, "Aufgegeben", 10, "Entfernt", 11, "Startphase vorbei");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
	/** names of winners are written like @captain+ray */
	private static final Pattern MENTION = Pattern.compile("(?<!\\S)@(\\S+)");

	EventGrid(List<Event> events) {
		addColumn(Event::getTurn).setKey("turn").setHeader("Zug").setSortable(true).setAutoWidth(true).setFlexGrow(0);
		addColumn(event -> type(event.getEventtype())).setKey("type").setHeader("Art").setSortable(true).setAutoWidth(true).setFlexGrow(0);
		// before slot and date: the tab is often narrow, what is cut off should matter least
		addColumn(event -> description(event.getDescription())).setKey("description").setHeader("Ereignis").setFlexGrow(1);
		addColumn(event -> event.getSlot() == 0 ? "" : String.valueOf(event.getSlot())).setKey("slot").setHeader("Slot")
				.setComparator(Comparator.comparingInt(Event::getSlot)).setAutoWidth(true).setFlexGrow(0);
		addColumn(event -> date(event.getDateadded())).setKey("date").setHeader("Datum").setAutoWidth(true).setFlexGrow(0)
				.setComparator(Comparator.comparing(Event::getDateadded, Comparator.nullsFirst(Comparator.naturalOrder())));
		NarrowScreen.hideColumns(this, List.of(getColumnByKey("date"), getColumnByKey("slot")));
		NarrowScreen.observe(this, narrow -> getColumnByKey("description").setWidth(narrow ? "10rem" : "18rem"));
		addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES, GridVariant.LUMO_WRAP_CELL_CONTENT);
		setAllRowsVisible(true);
		setItems(events);
	}

	static String type(int eventtype) {
		return TYPES.getOrDefault(eventtype, "Art " + eventtype);
	}

	static String description(String text) {
		return MENTION.matcher(text).replaceAll(match -> match.group(1).replace('+', ' ').replace("$", "\\$"));
	}

	private static String date(Date date) {
		return date == null ? "" : DATE.format(date.toInstant().atZone(ZoneId.systemDefault()));
	}
}
