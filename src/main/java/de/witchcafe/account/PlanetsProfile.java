package de.witchcafe.account;

/** the public profile of a planets.nu account; the description is written by its owner */
public record PlanetsProfile(long accountId, String name, String description) {
}
