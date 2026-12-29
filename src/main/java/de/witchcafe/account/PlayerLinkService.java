package de.witchcafe.account;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import de.witchcafe.account.PlayerLink.Proof;
import de.witchcafe.i18n.TextException;

/**
 * Links logins of other providers with planets.nu accounts, see ADR 0008. Users prove their account by
 * writing a code into its public description, so nobody has to enter a planets.nu password here;
 * admins can link accounts of people they know.
 */
@Service
public class PlayerLinkService {

    /** user ids of logins with a planets.nu account start with this */
    static final String PLANETS_USER = "planets:";

    static final Duration CODE_VALIDITY = Duration.ofMinutes(30);
    /** every check asks planets.nu */
    static final Duration CHECK_INTERVAL = Duration.ofSeconds(5);

    private static final Logger log = LoggerFactory.getLogger(PlayerLinkService.class);

    /** without characters that look alike */
    private static final String CODE_CHARACTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 10;

    private static class Pending {
        final String code;
        Instant expires;
        Instant lastCheck = Instant.MIN;

        Pending(String code) {
            this.code = code;
        }
    }

    private final PlayerLinkRepository repository;
    private final PlanetsProfileClient client;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    /** by login; only in memory, after a restart users get a new code */
    private final Map<String, Pending> codes = new HashMap<>();

    @Autowired
    public PlayerLinkService(PlayerLinkRepository repository, PlanetsProfileClient client) {
        this(repository, client, Clock.systemUTC());
    }

    PlayerLinkService(PlayerLinkRepository repository, PlanetsProfileClient client, Clock clock) {
        this.repository = repository;
        this.client = client;
        this.clock = clock;
    }

    /** a login with a planets.nu account already names its player */
    public static boolean canLink(String userId) {
        return !userId.startsWith(PLANETS_USER);
    }

    public Optional<PlayerLink> find(String userId) {
        return repository.findById(userId);
    }

    public List<PlayerLink> findAll() {
        return repository.findAll();
    }

    /** The code for this login. While it is valid it stays the same, and the time starts again. */
    public synchronized String startCode(String userId) {
        requireLinkable(userId);
        Instant now = clock.instant();
        codes.values().removeIf(pending -> pending.expires.isBefore(now));
        Pending pending = codes.computeIfAbsent(userId, id -> new Pending(createCode()));
        pending.expires = now.plus(CODE_VALIDITY);
        return pending.code;
    }

    /**
     * Links the login with the account, if its description contains the code of this login.
     *
     * @throws TextException if not, with the reason for the user
     */
    public PlayerLink confirmCode(String userId, String playerName) {
        requireLinkable(userId);
        String code = takeCheck(userId);
        PlanetsProfile profile = loadProfile(playerName);
        if (!profile.description().toUpperCase(Locale.ROOT).contains(code.toUpperCase(Locale.ROOT))) {
            throw new TextException("link.error.codeMissing", profile.name());
        }
        PlayerLink link = save(userId, profile, Proof.PROFILE_CODE);
        synchronized (this) {
            codes.remove(userId);
        }
        return link;
    }

    /** Links without a proof; only for admins, the caller has to check that. */
    public PlayerLink assign(String userId, String playerName) {
        requireLinkable(userId);
        return save(userId, loadProfile(playerName), Proof.ADMIN);
    }

    public void unlink(String userId) {
        repository.findById(userId).ifPresent(link -> {
            repository.delete(link);
            log.info("{} is no longer linked with planets.nu account {}", userId, link.getAccountId());
        });
    }

    private PlayerLink save(String userId, PlanetsProfile profile, Proof proof) {
        PlayerLink link = repository.save(new PlayerLink(userId, profile, proof, clock.instant()));
        log.info("{} is linked with planets.nu account {} ({})", userId, profile.accountId(), proof);
        return link;
    }

    /** the valid code of this login, unless it was checked just now */
    private synchronized String takeCheck(String userId) {
        Instant now = clock.instant();
        Pending pending = codes.get(userId);
        if (pending == null || pending.expires.isBefore(now)) {
            throw new TextException("link.error.expired");
        }
        if (pending.lastCheck.isAfter(now.minus(CHECK_INTERVAL))) {
            throw new TextException("link.error.tooFast");
        }
        pending.lastCheck = now;
        return pending.code;
    }

    private PlanetsProfile loadProfile(String playerName) {
        String name = playerName == null ? "" : playerName.strip();
        if (name.isEmpty()) {
            throw new TextException("link.error.noName");
        }
        try {
            return client.load(name).orElseThrow(() -> new TextException("link.error.unknown", name));
        } catch (IOException e) {
            log.warn("profile not loaded: {}", e.getMessage());
            throw new TextException("link.error.unavailable");
        }
    }

    private static void requireLinkable(String userId) {
        if (!canLink(userId)) {
            throw new IllegalArgumentException("a planets.nu login needs no link");
        }
    }

    private String createCode() {
        StringBuilder code = new StringBuilder("witch-");
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_CHARACTERS.charAt(random.nextInt(CODE_CHARACTERS.length())));
        }
        return code.toString();
    }
}
