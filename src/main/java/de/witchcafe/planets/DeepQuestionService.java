package de.witchcafe.planets;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/**
 * The questions of the deep player analyses in data/analysis/deep-questions.json. The file is
 * created with the standard questions on first use; questions added on the questions page are
 * appended. Aletheia reads the file and answers the active "aletheia" questions per dossier.
 */
@Service
public class DeepQuestionService {

	private static final String FILE = "deep-questions.json";
	private static final String COMMUNICATION = "Kommunikation", BEHAVIOUR = "Spielverhalten",
			QUOTES = "Erwähnungen von Plänen und Strategien";
	private static final List<DeepQuestion> STANDARD = List.of(
			auto("s1", "Wie viel und wie früh kommuniziert er?", COMMUNICATION),
			auto("s2", "Schreibt er andere zuerst an, oder wartet er ab?", COMMUNICATION),
			auto("s3", "Antwortet er, wenn man ihn anschreibt?", COMMUNICATION),
			auto("s4", "Mit wem schreibt er am meisten?", COMMUNICATION),
			auto("s5", "Wann baut er sein erstes Kriegsschiff, und wie viele Frachter vorher?", BEHAVIOUR),
			auto("s6", "Welche Rümpfe baut er bevorzugt?", BEHAVIOUR),
			auto("s7", "Wie schnell bringt er seine Tech auf Stufe 10?", BEHAVIOUR),
			auto("s8", "Wie stark ist seine Wirtschaft in Zug 30, und wie hoch ist seine Steuer?", BEHAVIOUR),
			auto("s9", "Übernimmt er fremde Schiffe?", BEHAVIOUR),
			auto("s10", "Welche Pläne und Strategien erwähnt er in Nachrichten? (Vorauswahl nach Stichworten)", QUOTES),
			aletheia("s11", "Wie ist sein Ton gegenüber Mitspielern (freundlich, fordernd, knapp, humorvoll)?"),
			aletheia("s12", "Hält er Absprachen und Allianzen ein, oder bricht er sie?"),
			aletheia("s13", "Welche Strategie verfolgt er erkennbar, und wie passt er sie an Rasse und Lage an?"),
			aletheia("s14", "Wie verhält er sich, wenn er unter Druck gerät oder angegriffen wird?"));

	private final GameAnalysisService analysisService;
	private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	DeepQuestionService(GameAnalysisService analysisService) {
		this.analysisService = analysisService;
	}

	private static DeepQuestion auto(String id, String text, String section) {
		return new DeepQuestion(id, text, DeepQuestion.AUTO, "standard", section, "2026-12-06", true);
	}

	private static DeepQuestion aletheia(String id, String text) {
		return new DeepQuestion(id, text, DeepQuestion.ALETHEIA, "standard", null, "2026-12-06", true);
	}

	private record QuestionFile(List<DeepQuestion> questions) {
	}

	private Path file() {
		return analysisService.getAnalysisDir().resolve(FILE);
	}

	/** all questions in their order; writes the standard questions if the file is missing */
	public synchronized List<DeepQuestion> findAll() {
		Path file = file();
		if (!Files.isRegularFile(file)) {
			save(STANDARD);
			return new ArrayList<>(STANDARD);
		}
		try {
			QuestionFile content = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), QuestionFile.class);
			return content == null || content.questions() == null ? new ArrayList<>() : new ArrayList<>(content.questions());
		}
		catch (Exception exc) {
			throw new IllegalStateException(String.format("reading %s failed: %s", file, exc.getMessage()), exc);
		}
	}

	/** adds a question for Aletheia and returns it */
	public synchronized DeepQuestion add(String text) {
		List<DeepQuestion> questions = findAll();
		int next = 1 + questions.stream().filter(question -> question.id().startsWith("f"))
				.mapToInt(question -> Integer.parseInt(question.id().substring(1))).max().orElse(0);
		DeepQuestion question = new DeepQuestion("f" + next, text.strip(), DeepQuestion.ALETHEIA, "frank", null,
				LocalDate.now().toString(), true);
		questions.add(question);
		save(questions);
		return question;
	}

	/** an inactive question is no longer answered; answers already written stay in the dossiers */
	public synchronized void setActive(String id, boolean active) {
		save(findAll().stream().map(question -> question.id().equals(id) ? question.withActive(active) : question).toList());
	}

	private void save(List<DeepQuestion> questions) {
		Path file = file();
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(FILE + ".tmp");
			Files.writeString(temp, gson.toJson(Map.of("questions", questions)), StandardCharsets.UTF_8);
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		}
		catch (IOException exc) {
			throw new IllegalStateException(String.format("writing %s failed: %s", file, exc.getMessage()), exc);
		}
	}
}
