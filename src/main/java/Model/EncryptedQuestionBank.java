package Model;

import java.util.List;

public class EncryptedQuestionBank {
    private static final String DELIMITER = "\t";
    private static final int NUM_PARTS = 7;

    static Question parseLine(String line) {
        if (line == null) {
            throw new IllegalArgumentException("Line cannot be null");
        }
        if (line.isBlank()) {
            throw new IllegalArgumentException("Line cannot be empty");
        }

        String[] parts = line.split(DELIMITER, -1);

        if (parts.length != NUM_PARTS) {
            throw new IllegalArgumentException("Got: " + parts.length +
                    ". But, line must contain exactly " + NUM_PARTS + " parts");
        }
        var questionText = parts[0];
        var answers = List.of(parts[1], parts[2], parts[3], parts[4]);
        var correctIndex = Integer.parseInt(parts[5]);
        var difficulty = QuestionDifficulty.valueOf(parts[6]);

        return new Question(questionText, answers, correctIndex, difficulty);
    }
}
