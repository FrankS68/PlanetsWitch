package de.witchcafe.planets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameAnalysisServiceTests {

	@Test
	void testFindByGame(@TempDir Path dir) throws Exception {
		for (String file : List.of("game42-slot10", "game42-slot2", "game421-slot1", "game142-slot3")) {
			String[] ids = file.replace("game", "").split("-slot");
			Files.writeString(dir.resolve(file + ".json"), String.format("{\"gameId\":%s,\"slot\":%s}", ids[0], ids[1]));
		}
		GameAnalysisService service = new GameAnalysisService(dir.toString(), "python");
		assertEquals(List.of(2, 10), service.findByGame(42).stream().map(GameAnalysis::slot).toList());
		assertEquals(List.of(), service.findByGame(7));
		assertEquals(List.of(), new GameAnalysisService(dir.resolve("none").toString(), "python").findByGame(42));
	}
}
