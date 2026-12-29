package de.witchcafe.planets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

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

	@Test
	void testFindPlayer(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("player-rend_draget.json"), "{\"username\":\"Rend Draget\"}");
		Files.writeString(dir.resolve("player-spin-deep.json"), "{\"username\":\"spin\"}");
		GameAnalysisService service = new GameAnalysisService(dir.toString(), "python");
		assertEquals("Rend Draget", service.findPlayer("rend draget").orElseThrow().username());
		assertEquals(true, service.findPlayer("spin").isEmpty());
		assertEquals(true, service.findPlayer(null).isEmpty());
	}

	@Test
	void testTwoPlayersOnOneSlot(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("game42-slot6.json"), "{\"gameId\":42,\"slot\":6,\"username\":\"spin\"}");
		Files.writeString(dir.resolve("game42-slot6-18834.json"), "{\"gameId\":42,\"slot\":6,\"username\":\"Rend Draget\"}");
		GameAnalysisService service = new GameAnalysisService(dir.toString(), "python");
		assertEquals("Rend Draget", service.find(42, 6, "rend draget").orElseThrow().username());
		assertEquals("spin", service.find(42, 6, "spin").orElseThrow().username());
		assertEquals(true, service.find(42, 6, "grobhammer").isEmpty());
		assertEquals(2, service.findByGame(42).size());
		assertEquals(2, service.findAll().size());
	}

	@Test
	void testFindPostmortemGames(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("postmortem-game42-slot6.json"), "{\"gameId\":42,\"slot\":6,\"username\":\"spin\"}");
		Files.writeString(dir.resolve("postmortem-game43-slot1-18834.json"), "{\"gameId\":43,\"slot\":1,\"username\":\"Spin\"}");
		Files.writeString(dir.resolve("postmortem-game44-slot2.json"), "{\"gameId\":44,\"slot\":2,\"username\":\"rend draget\"}");
		Files.writeString(dir.resolve("game45-slot2.json"), "{\"gameId\":45,\"slot\":2,\"username\":\"spin\"}");
		assertEquals(Set.of("42", "43"), new GameAnalysisService(dir.toString(), "python").findPostmortemGames("spin"));
	}

	@Test
	void testPostmortemWithAndWithoutCoalitions(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("postmortem-game42-slot6.json"), """
				{"gameId":42,"slot":6,"username":"spin","partnerships":[{"players":["a","b"],"own":false,"end":null,
				"steps":[{"turn":18,"level":"geteilte Aufklärung"}],"attackers":["a"]}],
				"text":{"summary":[],"developments":["d"],"opponents":[{"username":"a","text":"x"}],
				"coalitions":{"verdict":"belegt","text":["y"]},"turningPoints":[],"strengths":[],"mistakes":[],"lessons":[]}}""");
		Files.writeString(dir.resolve("postmortem-game43-slot6.json"), """
				{"gameId":43,"slot":6,"username":"spin","text":{"summary":["s"],"turningPoints":[]}}""");
		GameAnalysisService service = new GameAnalysisService(dir.toString(), "python");
		Postmortem current = service.findPostmortem(42, 6, "spin").orElseThrow();
		assertEquals(18, current.partnerships().get(0).steps().get(0).turn());
		assertEquals("belegt", current.text().coalitions().verdict());
		Postmortem older = service.findPostmortem(43, 6, "spin").orElseThrow();
		assertEquals(null, older.partnerships());
		assertEquals(null, older.text().coalitions());
	}

	@Test
	void testDialogueIsNoGameAnalysis(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("dialogue-game42-slot6.json"), """
				{"gameId":42,"slot":6,"username":"spin","review":{"summary":[],"findings":[
				{"kind":"Widerspruch","player":"spin","confidence":"belegt","title":"t","text":"x","turn":3,"messages":[7,9]}]}}""");
		GameAnalysisService service = new GameAnalysisService(dir.toString(), "python");
		assertEquals(List.of(7L, 9L), service.findDialogue(42, 6, "Spin").orElseThrow().review().findings().get(0).messages());
		assertEquals(true, service.findDialogue(42, 6, "grobhammer").isEmpty());
		assertEquals(true, service.find(42, 6, "spin").isEmpty());
		assertEquals(List.of(), service.findAll());
	}
}
