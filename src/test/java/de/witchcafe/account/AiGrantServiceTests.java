package de.witchcafe.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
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

import de.witchcafe.account.AiGrantService.Access;
import de.witchcafe.i18n.TextException;
import de.witchcafe.planets.DossierRequestService;
import de.witchcafe.planets.DossierRequestService.Request;

class AiGrantServiceTests {

    private static final String MORGANA = "discord:1";

    private final Map<String, AiGrant> stored = new HashMap<>();
    private final AiGrantRepository repository = mock(AiGrantRepository.class);
    private final DossierRequestService requests = mock(DossierRequestService.class);
    private final AiGrantService service = on("2026-12-30T12:00:00Z");

    private AiGrantService on(String now) {
        return new AiGrantService(repository, requests, Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
    }

    @BeforeEach
    void storeInMemory() {
        when(repository.existsById(any())).thenAnswer(call -> stored.containsKey(call.<String>getArgument(0)));
        when(repository.findById(any())).thenAnswer(call -> Optional.ofNullable(stored.get(call.<String>getArgument(0))));
        when(repository.save(any())).thenAnswer(call -> {
            AiGrant grant = call.getArgument(0);
            stored.put(grant.getUserId(), grant);
            return grant;
        });
        doAnswer(call -> stored.remove(call.<AiGrant>getArgument(0).getUserId())).when(repository).delete(any());
        when(requests.findPostmortem(anyLong(), anyInt(), any())).thenReturn(Optional.empty());
        when(requests.findDialogue(anyLong(), anyInt(), any())).thenReturn(Optional.empty());
        when(requests.find(any())).thenReturn(Optional.empty());
    }

    private Access morgana() {
        return service.accessOf(MORGANA, false);
    }

    @Test
    void onlyWithGrant() {
        assertFalse(morgana().mayRequest());
        service.grant(MORGANA);
        assertTrue(morgana().mayRequest());
        service.revoke(MORGANA);
        assertFalse(morgana().mayRequest());
        assertTrue(service.accessOf("planets:admin", true).mayRequest());
    }

    @Test
    void refusesAllKindsAfterRevoke() throws IOException {
        service.grant(MORGANA);
        Access access = morgana();
        service.revoke(MORGANA);
        assertThrows(TextException.class, () -> access.requestPostmortem(42, 4, "lomize"));
        assertThrows(TextException.class, () -> access.requestDialogue(42, 4, "lomize"));
        assertThrows(TextException.class, () -> access.requestDossier("lomize", false));
        verify(requests, never()).requestPostmortem(anyLong(), anyInt(), any());
        verify(requests, never()).requestDialogue(anyLong(), anyInt(), any());
        verify(requests, never()).request(any(), anyBoolean());
    }

    @Test
    void onePerDayForAllKindsTogether() throws IOException {
        service.grant(MORGANA);
        morgana().requestDossier("artemis", true);
        verify(requests).request("artemis", true);
        TextException refused = assertThrows(TextException.class, () -> morgana().requestPostmortem(42, 4, "lomize"));
        assertFalse(refused.getMessage().isBlank());
        assertThrows(TextException.class, () -> morgana().requestDialogue(42, 4, "lomize"));
        on("2026-12-31T00:00:01Z").accessOf(MORGANA, false).requestDialogue(42, 4, "lomize");
        verify(requests).requestDialogue(42, 4, "lomize");
        on("2027-01-01T00:00:01Z").accessOf(MORGANA, false).requestPostmortem(42, 4, "lomize");
        verify(requests).requestPostmortem(42, 4, "lomize");
    }

    @Test
    void adminsHaveNoLimitOfTheirOwn() throws IOException {
        Access admin = service.accessOf("planets:admin", true);
        admin.requestPostmortem(42, 4, "lomize");
        admin.requestDossier("lomize", false);
        verify(requests).request("lomize", false);
        assertEquals(0, stored.size());
    }

    @Test
    void openRequestDoesNotUseUpTheDay() throws IOException {
        service.grant(MORGANA);
        when(requests.findPostmortem(42, 4, "lomize")).thenReturn(Optional.of(
                new Request("lomize", false, "app", "waiting", "", null, null, "", "postmortem", 42L, 4)));
        morgana().requestPostmortem(42, 4, "lomize");
        verify(requests, never()).requestPostmortem(42, 4, "lomize");
        morgana().requestDossier("lomize", false);
        verify(requests).request("lomize", false);
    }
}
