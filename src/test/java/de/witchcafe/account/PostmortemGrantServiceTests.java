package de.witchcafe.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.witchcafe.i18n.TextException;
import de.witchcafe.planets.DossierRequestService;
import de.witchcafe.planets.DossierRequestService.Request;

class PostmortemGrantServiceTests {

    private static final String MORGANA = "discord:1";

    private final Map<String, PostmortemGrant> stored = new HashMap<>();
    private final PostmortemGrantRepository repository = mock(PostmortemGrantRepository.class);
    private final OwnPlayerService ownPlayer = mock(OwnPlayerService.class);
    private final DossierRequestService requests = mock(DossierRequestService.class);
    private final PostmortemGrantService service = on("2026-12-30T12:00:00Z");

    private PostmortemGrantService on(String now) {
        return new PostmortemGrantService(repository, ownPlayer, requests, Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
    }

    @BeforeEach
    void storeInMemory() {
        when(repository.existsById(any())).thenAnswer(call -> stored.containsKey(call.<String>getArgument(0)));
        when(repository.findById(any())).thenAnswer(call -> Optional.ofNullable(stored.get(call.<String>getArgument(0))));
        when(repository.save(any())).thenAnswer(call -> {
            PostmortemGrant grant = call.getArgument(0);
            stored.put(grant.getUserId(), grant);
            return grant;
        });
        doAnswer(call -> stored.remove(call.<PostmortemGrant>getArgument(0).getUserId())).when(repository).delete(any());
        when(ownPlayer.nameOf(any())).thenReturn(Optional.of("Lomize"));
        when(requests.findPostmortem(anyLong(), anyInt(), any())).thenReturn(Optional.empty());
    }

    @Test
    void onlyOwnGamesAndOnlyWithGrant() {
        assertFalse(service.requestablePlayers(MORGANA, false).test("lomize"));
        service.grant(MORGANA);
        assertTrue(service.requestablePlayers(MORGANA, false).test("lomize"));
        assertFalse(service.requestablePlayers(MORGANA, false).test("artemis"));
        service.revoke(MORGANA);
        assertFalse(service.requestablePlayers(MORGANA, false).test("lomize"));
        assertTrue(service.requestablePlayers("planets:admin", true).test("artemis"));
    }

    @Test
    void grantWithoutLinkedPlayerHasNoEffect() {
        when(ownPlayer.nameOf(any())).thenReturn(Optional.empty());
        service.grant(MORGANA);
        assertFalse(service.requestablePlayers(MORGANA, false).test("lomize"));
        assertFalse(service.requestablePlayers(MORGANA, false).test(null));
    }

    @Test
    void refusesRequestsWithoutGrantOrForOthers() throws IOException {
        assertThrows(TextException.class, () -> service.request(MORGANA, false, 42, 4, "lomize"));
        service.grant(MORGANA);
        assertThrows(TextException.class, () -> service.request(MORGANA, false, 42, 5, "artemis"));
        verify(requests, never()).requestPostmortem(anyLong(), anyInt(), any());
    }

    @Test
    void onePerDay() throws IOException {
        service.grant(MORGANA);
        service.request(MORGANA, false, 42, 4, "lomize");
        TextException refused = assertThrows(TextException.class, () -> service.request(MORGANA, false, 43, 4, "lomize"));
        assertFalse(refused.getMessage().isBlank());
        on("2026-12-31T00:00:01Z").request(MORGANA, false, 43, 4, "lomize");
        verify(requests).requestPostmortem(42, 4, "lomize");
        verify(requests).requestPostmortem(43, 4, "lomize");
    }

    @Test
    void adminsHaveNoLimitOfTheirOwn() throws IOException {
        service.request("planets:admin", true, 42, 4, "lomize");
        service.request("planets:admin", true, 43, 4, "artemis");
        verify(requests).requestPostmortem(43, 4, "artemis");
        assertEquals(0, stored.size());
    }

    @Test
    void openRequestDoesNotUseUpTheDay() throws IOException {
        service.grant(MORGANA);
        when(requests.findPostmortem(42, 4, "lomize")).thenReturn(Optional.of(
                new Request("lomize", false, "app", "waiting", "", null, null, "", "postmortem", 42L, 4)));
        service.request(MORGANA, false, 42, 4, "lomize");
        service.request(MORGANA, false, 43, 4, "lomize");
        verify(requests, never()).requestPostmortem(42, 4, "lomize");
        verify(requests).requestPostmortem(43, 4, "lomize");
    }
}
