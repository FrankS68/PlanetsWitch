package de.witchcafe.planets;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import de.witchcafe.planets.ui.GraphFilter;
import de.witchcafe.planets.ui.GraphFilter.Condition;
import de.witchcafe.planets.ui.GraphFilter.Operator;

/**
 * The saved searches of the graph view. A user sees the own ones and all public ones. Private names
 * are unique per user, public names among all public searches.
 */
@Service
public class SavedSearchService {

	/** who uses the searches: the user id and whether it is an admin */
	public record User(String id, boolean admin) {
	}

	static final String SEARCH_ME = "SearchMe";

	private final SavedSearchRepository savedSearchRepository;

	public SavedSearchService(SavedSearchRepository savedSearchRepository) {
		this.savedSearchRepository = savedSearchRepository;
	}

	/**
	 * the own and the public searches, oldest first; without any search of anybody, the public
	 * "SearchMe" (the former toolbar button) is created
	 */
	public List<SavedSearch> findVisible(User user) {
		if (savedSearchRepository.count() == 0) {
			GraphFilter searchMe = new GraphFilter(
					new Condition("Player", "name", Operator.IN, "lomize, hawkeye418, gráinne, moulliez d"));
			SavedSearch search = new SavedSearch(SEARCH_ME, null, true);
			search.setFilterJson(searchMe.toJson());
			savedSearchRepository.save(search);
		}
		return visible(user);
	}

	private List<SavedSearch> visible(User user) {
		return savedSearchRepository.findAllByOrderByCreatedAsc().stream()
				.filter(search -> search.isPublic() || isOwner(user, search)).toList();
	}

	/** the public search with this name, or the private one of the user */
	public Optional<SavedSearch> find(User user, String name, boolean isPublic) {
		return visible(user).stream()
				.filter(search -> search.isPublic() == isPublic && search.getName().equals(name)).findFirst();
	}

	private static boolean isOwner(User user, SavedSearch search) {
		return user.id().equals(search.getOwner());
	}

	/** own searches, admins also the public ones of others */
	public static boolean mayChange(User user, SavedSearch search) {
		return isOwner(user, search) || (user.admin() && search.isPublic());
	}

	/** false when the name belongs to a public search the user may not change */
	public boolean canSave(User user, String name, boolean isPublic) {
		return !isPublic || find(user, name, true).map(search -> mayChange(user, search)).orElse(true);
	}

	/**
	 * Saves under this name. A search with the same name and visibility is overwritten (and keeps its
	 * position and owner). An own search with the same name but the other visibility changes that;
	 * so does a public one without owner when an admin saves it as private, the admin then owns it.
	 * A public search of another user stays as it is, saving it as private creates an own copy.
	 */
	public SavedSearch save(User user, String name, boolean isPublic, String filterJson, String cypher) {
		if (!canSave(user, name, isPublic)) {
			throw new IllegalStateException("The public search belongs to another user");
		}
		SavedSearch search = find(user, name, isPublic)
				.or(() -> find(user, name, !isPublic).filter(other -> isOwner(user, other) || (user.admin() && other.getOwner() == null)))
				.orElseGet(() -> new SavedSearch(name, user.id(), isPublic));
		if (!isPublic) {
			search.setOwner(user.id());
		}
		search.setPublic(isPublic);
		search.setFilterJson(filterJson);
		search.setCypher(cypher);
		return savedSearchRepository.save(search);
	}

	public void delete(User user, SavedSearch search) {
		if (!mayChange(user, search)) {
			throw new IllegalStateException("The search belongs to another user");
		}
		savedSearchRepository.delete(search);
	}
}
