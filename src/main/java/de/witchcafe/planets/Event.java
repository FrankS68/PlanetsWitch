package de.witchcafe.planets;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.Locale;

import org.springframework.data.annotation.Transient;

import com.google.gson.internal.LinkedTreeMap;

public class Event {

	/** thread-safe, events are loaded in the background */
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("M/d/yyyy h:mm:ss a", Locale.ENGLISH);
	private Date dateadded;
	@Transient
	private String targetid;
	@Transient
	private String 
		playerid,accountid,id,
		description,
		eventtype,
		turn;
	public static Event parse(LinkedTreeMap<String, Object> eventData) {
		Event event = new Event();
		event.accountid = eventData.get("accountid").toString();
		try {
			event.dateadded = Date.from(LocalDateTime.parse(eventData.get("dateadded").toString(), DATE)
					.atZone(ZoneId.systemDefault()).toInstant());
		} catch (DateTimeParseException e) {
			e.printStackTrace();
		}
		event.id = eventData.get("id").toString();
		event.targetid = eventData.get("targetid").toString();
		event.playerid = eventData.get("playerid").toString();
		event.description = eventData.get("description").toString();
		event.turn = eventData.get("turn").toString();
		event.eventtype = eventData.get("eventtype").toString();
		// TODO Auto-generated method stub
		return event;
	}
	
	/** null if planets.nu sent no readable date */
	public Date getDateadded() {
		return dateadded;
	}

	public int getTurn() {
		return (int) Double.parseDouble(turn);
	}

	/** the slot the event is about, 0 if it is about the whole game */
	public int getSlot() {
		return (int) Double.parseDouble(playerid);
	}

	public int getEventtype() {
		return (int) Double.parseDouble(eventtype);
	}

	public String getDescription() {
		return description;
	}

	@Override
	public String toString() {
		return String.format("%s: %s", turn, description);
	}

}
