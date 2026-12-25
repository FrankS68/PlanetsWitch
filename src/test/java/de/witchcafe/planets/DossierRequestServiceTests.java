package de.witchcafe.planets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import de.witchcafe.planets.DossierRequestService.Request;

class DossierRequestServiceTests {

	@Test
	void testRequestPostmortem(@TempDir Path dir) throws Exception {
		DossierRequestService service = new DossierRequestService(dir.toString(), false);
		assertTrue(service.findPostmortem(42, 4, "lomize").isEmpty());
		service.requestPostmortem(42, 4, "lomize");
		// tools/dossier_run.py reads these fields
		String json = Files.readString(dir.resolve("postmortem-42-4-lomize.json"));
		assertTrue(json.contains("\"kind\": \"postmortem\"") && json.contains("\"gameId\": 42") && json.contains("\"slot\": 4"), json);
		Request request = service.findPostmortem(42, 4, "lomize").orElseThrow();
		assertTrue(request.isOpen());
		assertEquals("lomize", request.username());
		assertTrue(service.findPostmortem(42, 4, "the successor").isEmpty());
		assertTrue(service.find("lomize").isEmpty());
	}

	@Test
	void testRequestDialogue(@TempDir Path dir) throws Exception {
		DossierRequestService service = new DossierRequestService(dir.toString(), false);
		service.requestDialogue(42, 4, "lomize");
		String json = Files.readString(dir.resolve("dialogue-42-4-lomize.json"));
		assertTrue(json.contains("\"kind\": \"dialogue\""), json);
		assertTrue(service.findDialogue(42, 4, "lomize").orElseThrow().isOpen());
		assertTrue(service.findPostmortem(42, 4, "lomize").isEmpty());
	}

	@Test
	void testRequestDossierIsFiledOnce(@TempDir Path dir) throws Exception {
		DossierRequestService service = new DossierRequestService(dir.toString(), false);
		service.request("Moulliez D", true);
		assertTrue(service.request("Moulliez D", false).everything());
		assertTrue(Files.exists(dir.resolve("moulliez_d.json")));
	}

	@Test
	void testAdminOnly(@TempDir Path dir) {
		DossierRequestService everyone = new DossierRequestService(dir.toString(), false);
		assertTrue(everyone.mayRequest(false) && everyone.mayRequest(true));
		DossierRequestService adminOnly = new DossierRequestService(dir.toString(), true);
		assertTrue(adminOnly.mayRequest(true) && !adminOnly.mayRequest(false));
	}
}
