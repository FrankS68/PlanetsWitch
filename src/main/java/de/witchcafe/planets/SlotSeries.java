package de.witchcafe.planets;

import java.util.List;
import java.util.SortedMap;

/** one value per turn of one slot, with the players the slot had */
public record SlotSeries(int slot, String raceid, List<SlotOccupancy> stays, SortedMap<Integer, Double> values) {
}
