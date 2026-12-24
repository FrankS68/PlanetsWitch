package de.witchcafe.planets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.witchcafe.planets.SavedSearchService.User;

class SavedSearchServiceTests {

	private static final User MERLIN = new User("planets:merlin", true);
	private static final User MORGANA = new User("planets:morgana", false);
	private static final User NIMUE = new User("planets:nimue", false);

	private final List<SavedSearch> stored = new ArrayList<>();
	private final SavedSearchRepository repository = mock(SavedSearchRepository.class);
	private final SavedSearchService service = new SavedSearchService(repository);

	@BeforeEach
	void storeInList() {
		when(repository.count()).thenAnswer(call -> (long) stored.size());
		when(repository.findAllByOrderByCreatedAsc()).thenAnswer(call -> List.copyOf(stored));
		when(repository.save(any())).thenAnswer(call -> {
			SavedSearch search = call.getArgument(0);
			if (!stored.contains(search)) {
				stored.add(search);
			}
			return search;
		});
		doAnswer(call -> stored.remove(call.getArgument(0))).when(repository).delete(any());
	}

	private List<String> names(User user) {
		return service.findVisible(user).stream().map(SavedSearch::getName).toList();
	}

	@Test
	void privateSearchesAreOnlyVisibleToTheirOwnerNotEvenToAdmins() {
		service.save(MORGANA, "geheim", false, "{}", null);
		service.save(MORGANA, "offen", true, "{}", null);
		assertEquals(List.of("geheim", "offen"), names(MORGANA));
		assertEquals(List.of("offen"), names(NIMUE));
		assertEquals(List.of("offen"), names(MERLIN));
	}

	@Test
	void sameNameOfTwoUsersAreTwoSearches() {
		service.save(MORGANA, "meine", false, "a", null);
		service.save(NIMUE, "meine", false, "b", null);
		assertEquals("a", service.find(MORGANA, "meine", false).orElseThrow().getFilterJson());
		assertEquals("b", service.find(NIMUE, "meine", false).orElseThrow().getFilterJson());
	}

	@Test
	void publicSearchIsChangedOnlyByOwnerAndAdmin() {
		SavedSearch search = service.save(MORGANA, "offen", true, "a", null);
		assertFalse(service.canSave(NIMUE, "offen", true));
		assertThrows(IllegalStateException.class, () -> service.save(NIMUE, "offen", true, "b", null));
		assertThrows(IllegalStateException.class, () -> service.delete(NIMUE, search));
		service.save(MERLIN, "offen", true, "c", null);
		assertEquals("c", search.getFilterJson());
		assertEquals("planets:morgana", search.getOwner());
		service.delete(MORGANA, search);
		assertTrue(stored.isEmpty());
	}

	@Test
	void savingWithOtherVisibilityMovesTheOwnSearch() {
		service.save(MORGANA, "meine", false, "a", null);
		service.save(MORGANA, "meine", true, "a", null);
		assertEquals(1, stored.size());
		assertEquals(List.of("meine"), names(NIMUE));
		service.save(MORGANA, "meine", false, "a", null);
		assertEquals(1, stored.size());
		assertFalse(names(MERLIN).contains("meine"));
	}

	@Test
	void privateCopyOfForeignPublicSearchLeavesItUntouched() {
		SavedSearch search = service.save(MORGANA, "offen", true, "a", null);
		service.save(MERLIN, "offen", false, "b", null);
		assertEquals(2, stored.size());
		assertTrue(search.isPublic());
		assertEquals("a", search.getFilterJson());
	}

	@Test
	void searchesFromBeforeTheLoginArePublicAndOnlyChangedByAdmins() {
		stored.add(new SavedSearch("alt", null, false));
		assertEquals(List.of("alt"), names(NIMUE));
		assertFalse(service.canSave(NIMUE, "alt", true));
		assertTrue(service.canSave(MERLIN, "alt", true));
	}

	@Test
	void adminMakesSearchWithoutOwnerPrivate() {
		stored.add(new SavedSearch("alt", null, true));
		service.save(MERLIN, "alt", false, "a", null);
		assertEquals(1, stored.size());
		assertEquals("planets:merlin", stored.get(0).getOwner());
		assertFalse(names(NIMUE).contains("alt"));
	}

	@Test
	void normalUserOnlyGetsACopyOfSearchWithoutOwner() {
		stored.add(new SavedSearch("alt", null, true));
		service.save(MORGANA, "alt", false, "a", null);
		assertEquals(2, stored.size());
		assertEquals(List.of("alt"), names(NIMUE));
	}

	@Test
	void firstSearchIsThePublicSearchMe() {
		assertEquals(List.of("SearchMe"), names(NIMUE));
	}
}
