package de.witchcafe.account;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import de.witchcafe.i18n.TextException;
import de.witchcafe.planets.DossierRequestService;

/**
 * Who may have post mortems created, see ADR 0010: admins any, users admitted by an admin those of
 * their own games, one per day. The same on every server.
 */
@Service
public class PostmortemGrantService {

    private static final Logger log = LoggerFactory.getLogger(PostmortemGrantService.class);

    private final PostmortemGrantRepository repository;
    private final OwnPlayerService ownPlayer;
    private final DossierRequestService requests;
    private final Clock clock;

    @Autowired
    public PostmortemGrantService(PostmortemGrantRepository repository, OwnPlayerService ownPlayer,
            DossierRequestService requests) {
        this(repository, ownPlayer, requests, Clock.systemDefaultZone());
    }

    PostmortemGrantService(PostmortemGrantRepository repository, OwnPlayerService ownPlayer,
            DossierRequestService requests, Clock clock) {
        this.repository = repository;
        this.ownPlayer = ownPlayer;
        this.requests = requests;
        this.clock = clock;
    }

    public List<PostmortemGrant> findAll() {
        return repository.findAll();
    }

    /** Only for admins, the caller has to check that. */
    public synchronized void grant(String userId) {
        if (!repository.existsById(userId)) {
            repository.save(new PostmortemGrant(userId, clock.instant()));
            log.info("{} may request post mortems", userId);
        }
    }

    public synchronized void revoke(String userId) {
        repository.findById(userId).ifPresent(grant -> {
            repository.delete(grant);
            log.info("{} may no longer request post mortems", userId);
        });
    }

    /** the players whose post mortems this user may request; looks the user up once, so ask it once per list */
    public Predicate<String> requestablePlayers(String userId, boolean admin) {
        if (admin) {
            return username -> true;
        }
        String own = repository.existsById(userId) ? ownPlayer.nameOf(userId).orElse(null) : null;
        return username -> own != null && own.equalsIgnoreCase(username);
    }

    /**
     * Files the request, unless one for the same post mortem is open.
     *
     * @throws TextException if the user may not, or not again today
     */
    public synchronized void request(String userId, boolean admin, long gameId, int slot, String username) throws IOException {
        // the grant may have been withdrawn since the button was shown
        if (!requestablePlayers(userId, admin).test(username)) {
            throw new TextException("grant.error.notAllowed");
        }
        if (requests.findPostmortem(gameId, slot, username).filter(DossierRequestService.Request::isOpen).isPresent()) {
            return;
        }
        if (admin) {
            requests.requestPostmortem(gameId, slot, username);
            return;
        }
        PostmortemGrant grant = repository.findById(userId).orElseThrow(() -> new TextException("grant.error.notAllowed"));
        LocalDate today = LocalDate.now(clock);
        if (today.equals(grant.getLastRequestDay())) {
            throw new TextException("grant.error.today");
        }
        requests.requestPostmortem(gameId, slot, username);
        grant.setLastRequestDay(today);
        repository.save(grant);
    }
}
