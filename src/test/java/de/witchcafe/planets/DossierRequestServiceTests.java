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
		DossierRequestService service = new DossierRequestService(dir.toString());
		assertTrue(service.findPostmortem(42, 4).isEmpty());
		service.requestPostmortem(42, 4, "lomize");
		// tools/dossier_run.py reads these fields
		String json = Files.readString(dir.resolve("postmortem-42-4.json"));
		assertTrue(json.contains("\"kind\": \"postmortem\"") && json.contains("\"gameId\": 42") && json.contains("\"slot\": 4"), json);
		Request request = service.findPostmortem(42, 4).orElseThrow();
		assertTrue(request.isOpen());
		assertEquals("lomize", request.username());
		assertTrue(service.find("lomize").isEmpty());
	}

	@Test
	void testRequestDossierIsFiledOnce(@TempDir Path dir) throws Exception {
		DossierRequestService service = new DossierRequestService(dir.toString());
		service.request("Moulliez D", true);
		assertTrue(service.request("Moulliez D", false).everything());
		assertTrue(Files.exists(dir.resolve("moulliez_d.json")));
	}
}
