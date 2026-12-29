package de.witchcafe.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.witchcafe.account.PlayerLink.Proof;
import de.witchcafe.i18n.TextException;
import de.witchcafe.i18n.Texts;
import de.witchcafe.planets.RecentGamesService;

class PlayerLinkServiceTests {

    private static final String MORGANA = "discord:1";
    private static final String MALLORY = "discord:2";

    private static class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-29T12:00:00Z");

        @Override
        public Instant instant() { return now; }

        @Override
        public ZoneId getZone() { return ZoneOffset.UTC; }

        @Override
        public Clock withZone(ZoneId zone) { return this; }
    }

    private final Map<String, PlayerLink> stored = new HashMap<>();
    private final PlayerLinkRepository repository = mock(PlayerLinkRepository.class);
    private final PlanetsProfileClient client = mock(PlanetsProfileClient.class);
    private final TestClock clock = new TestClock();
    private final PlayerLinkService service = new PlayerLinkService(repository, client, clock);

    @BeforeEach
    void storeInMemory() throws IOException {
        when(repository.findById(any())).thenAnswer(call -> Optional.ofNullable(stored.get(call.getArgument(0))));
        when(repository.save(any())).thenAnswer(call -> {
            PlayerLink link = call.getArgument(0);
            stored.put(link.getUserId(), link);
            return link;
        });
        doAnswer(call -> stored.remove(call.<PlayerLink>getArgument(0).getUserId())).when(repository).delete(any());
        when(client.load(anyString())).thenReturn(Optional.empty());
        describe("");
    }

    private void describe(String description) throws IOException {
        when(client.load("LOMIZE")).thenReturn(Optional.of(new PlanetsProfile(42, "lomize", description)));
    }

    private void assertRefused(String key, String userId, String name) {
        TextException e = assertThrows(TextException.class, () -> service.confirmCode(userId, name));
        assertTrue(e.getMessage().startsWith(Texts.t(key).split("%s")[0]), e.getMessage());
        assertTrue(stored.isEmpty());
        clock.now = clock.now.plus(PlayerLinkService.CHECK_INTERVAL);
    }

    @Test
    void codeInTheDescriptionLinks() throws IOException {
        String code = service.startCode(MORGANA);
        assertRefused("link.error.codeMissing", MORGANA, "LOMIZE");

        describe("Hello<br/>" + code + " bye");
        PlayerLink link = service.confirmCode(MORGANA, " LOMIZE ");

        assertEquals("lomize", link.getPlayerName(), "as planets.nu spells it");
        assertEquals(42, link.getAccountId());
        assertEquals(Proof.PROFILE_CODE, link.getProof());
        assertNotEquals(code, service.startCode(MORGANA), "a used code is not valid again");
    }

    @Test
    void codeOfAnotherLoginDoesNotCount() throws IOException {
        describe(service.startCode(MORGANA));
        service.startCode(MALLORY);
        assertRefused("link.error.codeMissing", MALLORY, "LOMIZE");
    }

    @Test
    void withoutValidCodeNothingIsChecked() throws IOException {
        assertRefused("link.error.expired", MORGANA, "LOMIZE");
        describe(service.startCode(MORGANA));
        clock.now = clock.now.plus(PlayerLinkService.CODE_VALIDITY).plusSeconds(1);
        assertRefused("link.error.expired", MORGANA, "LOMIZE");
    }

    @Test
    void openingAgainKeepsTheCode() {
        String code = service.startCode(MORGANA);
        clock.now = clock.now.plus(Duration.ofMinutes(20));
        assertEquals(code, service.startCode(MORGANA));
        clock.now = clock.now.plus(Duration.ofMinutes(20));
        assertEquals(code, service.startCode(MORGANA));
    }

    @Test
    void reasonsForRefusal() throws IOException {
        service.startCode(MORGANA);
        assertRefused("link.error.noName", MORGANA, " ");
        assertRefused("link.error.unknown", MORGANA, "nobody");
        when(client.load("down")).thenThrow(new IOException("timeout"));
        assertRefused("link.error.unavailable", MORGANA, "down");

        assertThrows(TextException.class, () -> service.confirmCode(MORGANA, "LOMIZE"));
        assertRefused("link.error.tooFast", MORGANA, "LOMIZE");
    }

    @Test
    void adminAssignsAndUnlinks() {
        assertEquals(Proof.ADMIN, service.assign(MORGANA, "LOMIZE").getProof());
        service.unlink(MORGANA);
        assertTrue(stored.isEmpty());
        assertThrows(TextException.class, () -> service.assign(MORGANA, "nobody"));
    }

    @Test
    void planetsLoginsAreNotLinked() {
        assertFalse(PlayerLinkService.canLink("planets:lomize"));
        assertThrows(IllegalArgumentException.class, () -> service.startCode("planets:lomize"));
        assertThrows(IllegalArgumentException.class, () -> service.assign("planets:lomize", "LOMIZE"));
    }

    @Test
    void ownPlayer() {
        RecentGamesService games = mock(RecentGamesService.class);
        when(games.exactName("lomize")).thenReturn(Optional.of("Lomize"));
        when(games.nameOfAccount(42)).thenReturn(Optional.empty());
        OwnPlayerService own = new OwnPlayerService(service, games);

        assertEquals(Optional.of("Lomize"), own.nameOf("planets:lomize"));
        assertEquals(Optional.empty(), own.nameOf(MORGANA));
        service.assign(MORGANA, "LOMIZE");
        assertEquals(Optional.of("lomize"), own.nameOf(MORGANA));
        when(games.nameOfAccount(42)).thenReturn(Optional.of("renamed"));
        assertEquals(Optional.of("renamed"), own.nameOf(MORGANA));
    }
}
