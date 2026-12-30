package de.witchcafe.account;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import de.witchcafe.i18n.TextException;
import de.witchcafe.planets.DossierRequestService;
import de.witchcafe.planets.DossierRequestService.Request;

/**
 * Who may have analyses created that cost Claude tokens (post mortems, dossiers, reviews of dialogues),
 * see ADR 0010: admins, and users admitted by an admin with one per day. The same on every server.
 */
@Service
public class AiGrantService {

    private static final Logger log = LoggerFactory.getLogger(AiGrantService.class);

    private interface Filing {
        void file() throws IOException;
    }

    private final AiGrantRepository repository;
    private final DossierRequestService requests;
    private final Clock clock;

    @Autowired
    public AiGrantService(AiGrantRepository repository, DossierRequestService requests) {
        this(repository, requests, Clock.systemDefaultZone());
    }

    AiGrantService(AiGrantRepository repository, DossierRequestService requests, Clock clock) {
        this.repository = repository;
        this.requests = requests;
        this.clock = clock;
    }

    public List<AiGrant> findAll() {
        return repository.findAll();
    }

    /** Only for admins, the caller has to check that. */
    public synchronized void grant(String userId) {
        if (!repository.existsById(userId)) {
            repository.save(new AiGrant(userId, clock.instant()));
            log.info("{} may request AI analyses", userId);
        }
    }

    public synchronized void revoke(String userId) {
        repository.findById(userId).ifPresent(grant -> {
            repository.delete(grant);
            log.info("{} may no longer request AI analyses", userId);
        });
    }

    /** what this user may have created */
    public Access accessOf(String userId, boolean admin) {
        return new Access(userId, admin);
    }

    /**
     * Files requests for one user. They do nothing if the same one is open already, and throw a
     * TextException if the user may not, or not again today.
     */
    public class Access {

        private final String userId;
        private final boolean admin;

        private Access(String userId, boolean admin) {
            this.userId = userId;
            this.admin = admin;
        }

        public boolean mayRequest() {
            return admin || repository.existsById(userId);
        }

        public void requestPostmortem(long gameId, int slot, String username) throws IOException {
            request(this, requests.findPostmortem(gameId, slot, username),
                    () -> requests.requestPostmortem(gameId, slot, username));
        }

        public void requestDialogue(long gameId, int slot, String username) throws IOException {
            request(this, requests.findDialogue(gameId, slot, username),
                    () -> requests.requestDialogue(gameId, slot, username));
        }

        /** everything renews the current answers, too */
        public void requestDossier(String username, boolean everything) throws IOException {
            request(this, requests.find(username), () -> requests.request(username, everything));
        }
    }

    private synchronized void request(Access access, Optional<Request> last, Filing filing) throws IOException {
        // read again: the grant may have been withdrawn since the button was shown
        AiGrant grant = access.admin ? null
                : repository.findById(access.userId).orElseThrow(() -> new TextException("grant.error.notAllowed"));
        if (last.filter(Request::isOpen).isPresent()) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        if (grant != null && today.equals(grant.getLastRequestDay())) {
            throw new TextException("grant.error.today");
        }
        filing.file();
        if (grant != null) {
            grant.setLastRequestDay(today);
            repository.save(grant);
        }
    }
}
