package Controller.game;

import Model.board.Board;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.SquareType;
import Model.player.Piece;
import Model.player.PlayerColor;
import View.game.BoardView.BoardSquare;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class HardBoardSquaresTest {

    private static Map<String, Long> countByKind(BoardSquares board) {
        return board.squares().stream().collect(Collectors.groupingBy(BoardSquare::kind, Collectors.counting()));
    }

    private static BoardSquare at(BoardSquares board, int row, int column) {
        return board.squares().stream().filter(s -> s.row() == row && s.column() == column).findFirst().orElse(null);
    }

    private static List<BoardSquare> ofKind(BoardSquares board, String kind) {
        return board.squares().stream().filter(s -> s.kind().equals(kind)).toList();
    }

    @Test
    void hardBoardIsTheFullNineteenByNineteenGridWithEveryKindOfSquare() {
        BoardSquares hard = BoardSquares.hard();
        assertEquals(19, hard.gridSize());
        assertEquals(Map.of("path", 148L, "protected", 12L, "question", 9L, "surprise", 3L, "start", 4L,
                "arrow", 12L, "home", 20L, "finish", 4L, "castle", 144L), countByKind(hard));
        assertEquals(Map.of("Easy", 3L, "Medium", 3L, "Hard", 3L), ofKind(hard, "question").stream()
                .collect(Collectors.groupingBy(BoardSquare::level, Collectors.counting())));
        for (BoardSquare square : hard.squares()) {
            assertTrue(square.row() >= 0 && square.row() < 19 && square.column() >= 0 && square.column() < 19);
        }
    }

    @Test
    void theGridIsNotShiftedSoBoardAndScreenCoordinatesAgree() {
        BoardSquares hard = BoardSquares.hard();
        assertEquals(0, hard.gridRow(new Position(0, 5)));
        assertEquals(5, hard.gridColumn(new Position(0, 5)));
        assertEquals(18, hard.gridRow(new Position(18, 18)));
    }

    @Test
    void theOuterPathIsDrawnAllRoundWithTheFourStartsInItsCorners() {
        BoardSquares hard = BoardSquares.hard();
        for (int i = 0; i < 19; i++) {
            for (BoardSquare square : List.of(at(hard, 0, i), at(hard, 18, i), at(hard, i, 0), at(hard, i, 18))) {
                assertNotNull(square);
                assertTrue(Set.of("path", "protected", "question", "surprise", "start", "arrow").contains(square.kind()),
                        "outer path square " + square);
            }
        }
        assertEquals(new BoardSquare(0, 0, "start", "Green", null, null), at(hard, 0, 0));
        assertEquals(new BoardSquare(0, 18, "start", "Yellow", null, null), at(hard, 0, 18));
        assertEquals(new BoardSquare(18, 18, "start", "Blue", null, null), at(hard, 18, 18));
        assertEquals(new BoardSquare(18, 0, "start", "Red", null, null), at(hard, 18, 0));
    }

    @Test
    void formerMediumStartsAreNoLongerStarts() {
        BoardSquares hard = BoardSquares.hard();
        for (int[] former : new int[][]{{1, 1}, {1, 17}, {17, 17}, {17, 1}}) {
            assertNotEquals("start", at(hard, former[0], former[1]).kind());
        }
    }

    @Test
    void threeArrowsPerColourAllPointTheWayThatColourTurns() {
        BoardSquares hard = BoardSquares.hard();
        Map<String, String> expected = Map.of("Green", "right", "Yellow", "down", "Blue", "left", "Red", "up");
        Map<String, List<BoardSquare>> arrows = ofKind(hard, "arrow").stream()
                .collect(Collectors.groupingBy(BoardSquare::colour));
        assertEquals(expected.keySet(), arrows.keySet());
        for (Map.Entry<String, List<BoardSquare>> colour : arrows.entrySet()) {
            assertEquals(3, colour.getValue().size(), colour.getKey());
            assertEquals(Set.of(expected.get(colour.getKey())),
                    colour.getValue().stream().map(BoardSquare::direction).collect(Collectors.toSet()), colour.getKey());
        }
        // From the outer path inwards, one ring per arrow
        assertEquals(new BoardSquare(7, 0, "arrow", "Green", null, "right"), at(hard, 7, 0));
        assertEquals(new BoardSquare(8, 1, "arrow", "Green", null, "right"), at(hard, 8, 1));
        assertEquals(new BoardSquare(9, 2, "arrow", "Green", null, "right"), at(hard, 9, 2));
        assertEquals(new BoardSquare(0, 11, "arrow", "Yellow", null, "down"), at(hard, 0, 11));
        assertEquals(new BoardSquare(11, 18, "arrow", "Blue", null, "left"), at(hard, 11, 18));
        assertEquals(new BoardSquare(18, 7, "arrow", "Red", null, "up"), at(hard, 18, 7));
    }

    @Test
    void specialSquaresAreExactlyWhereTheBoardPlacedThem() {
        Board board = Board.createHard(new Random(11));
        BoardSquares hard = BoardSquares.of(board, PlayerRouteFactory.createHard());
        Map<String, SquareType> kinds = Map.of("protected", SquareType.PROTECTED,
                "question", SquareType.QUESTION, "surprise", SquareType.SURPRISE);
        for (Map.Entry<String, SquareType> kind : kinds.entrySet()) {
            for (BoardSquare square : ofKind(hard, kind.getKey())) {
                assertEquals(kind.getValue(), board.squareAt(new Position(square.row(), square.column())).type());
            }
        }
        for (BoardSquare question : ofKind(hard, "question")) {
            assertEquals(question.level().toUpperCase(), board.squareAt(
                    new Position(question.row(), question.column())).questionDifficulty().name());
        }
    }

    @Test
    void eachNewHardBoardPlacesItsSpecialSquaresAfresh() {
        Set<Set<List<Integer>>> layouts = new java.util.HashSet<>();
        for (int seed = 1; seed <= 5; seed++) {
            BoardSquares hard = BoardSquares.of(Board.createHard(new Random(seed)), PlayerRouteFactory.createHard());
            layouts.add(ofKind(hard, "protected").stream()
                    .map(s -> List.of(s.row(), s.column())).collect(Collectors.toSet()));
        }
        assertTrue(layouts.size() > 1, "different seeds give different protected squares");
    }

    @Test
    void everySquareHasItsOwnCoordinateInsideTheGrid() {
        // The screen draws one square per (row, column): no coordinate may be given twice
        BoardSquares hard = BoardSquares.of(Board.createHard(new Random(42)), PlayerRouteFactory.createHard());
        Set<List<Integer>> coordinates = new java.util.HashSet<>();
        for (BoardSquare square : hard.squares()) {
            assertTrue(square.row() >= 0 && square.row() < hard.gridSize()
                    && square.column() >= 0 && square.column() < hard.gridSize(), "inside the grid: " + square);
            assertTrue(coordinates.add(List.of(square.row(), square.column())), "given twice: " + square);
        }
        assertEquals(hard.squares().size(), coordinates.size());
    }

    @Test
    void convertingTheSameBoardTwiceGivesTheSameSquaresInTheSameOrder() {
        // The conversion depends only on the board and its routes, so it is repeatable
        Board board = Board.createHard(new Random(42));
        var routes = PlayerRouteFactory.createHard();
        BoardSquares first = BoardSquares.of(board, routes);
        BoardSquares second = BoardSquares.of(board, routes);
        assertEquals(first.gridSize(), second.gridSize());
        assertEquals(first.squares(), second.squares());
    }

    @Test
    void convertingTheBoardLeavesItsPiecesWhereTheyWere() {
        // BoardSquares only reads the board: pieces placed before the conversion stay on their squares
        Board board = Board.createHard(new Random(42));
        Piece green = new Piece(PlayerColor.GREEN, 1);
        Piece red = new Piece(PlayerColor.RED, 2);
        Piece blue = new Piece(PlayerColor.BLUE, 3);
        board.placePiece(green, new Position(0, 0));
        board.placePiece(red, new Position(18, 0));
        board.placePiece(blue, new Position(0, 5));
        Map<Position, List<Piece>> before = board.occupancy();

        BoardSquares.of(board, PlayerRouteFactory.createHard());

        assertEquals(before, board.occupancy());
        assertEquals(List.of(green), board.piecesAt(new Position(0, 0)));
        assertEquals(List.of(red), board.piecesAt(new Position(18, 0)));
        assertEquals(List.of(blue), board.piecesAt(new Position(0, 5)));
    }
}
