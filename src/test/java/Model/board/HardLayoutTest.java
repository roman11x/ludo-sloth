package Model.board;

import Model.game.MoveRules;
import Model.player.Piece;
import Model.player.PlayerColor;
import Model.question.QuestionDifficulty;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class HardLayoutTest {
    private List<Square> squares(Board board) {
        List<Square> result = new ArrayList<>();
        for (int row = 0; row < Board.STORAGE_SIZE; row++) {
            for (int column = 0; column < Board.STORAGE_SIZE; column++) {
                result.add(board.squareAt(new Position(row, column)));
            }
        }
        return result;
    }

    private boolean onPerimeter(Position p, int min, int max) {
        return p.row() >= min && p.row() <= max && p.column() >= min && p.column() <= max
                && (p.row() == min || p.row() == max || p.column() == min || p.column() == max);
    }

    private boolean onInnerPath(Position p) {
        int row = p.row(), column = p.column();
        return ((row == 8 || row == 10) && ((column >= 2 && column <= 7)
                || (column >= 11 && column <= 16)))
                || ((column == 8 || column == 10) && ((row >= 2 && row <= 7)
                || (row >= 11 && row <= 16)))
                || List.of(new Position(2, 9), new Position(9, 16),
                new Position(16, 9), new Position(9, 2)).contains(p);
    }

    private boolean onCommonPath(Position p) {
        return onPerimeter(p, 0, 18) || onPerimeter(p, 1, 17) || onInnerPath(p);
    }

    private boolean special(Square square) {
        return List.of(SquareType.PROTECTED, SquareType.QUESTION, SquareType.SURPRISE).contains(square.type());
    }

    private long count(Board board, SquareType type) {
        return squares(board).stream().filter(s -> s.type() == type).count();
    }

    private Map<Position, String> definitions(Board board) {
        Map<Position, String> result = new HashMap<>();
        for (Square square : squares(board)) {
            result.put(square.position(), square.type() + ":" + square.associatedColor()
                    + ":" + square.status() + ":" + square.questionDifficulty());
        }
        return result;
    }

    @Test
    void bothFactoriesAndBothTemplateEntryPointsBuildEmptyHardBoards() {
        for (Board board : List.of(Board.createHard(), Board.createHard(new Random(42)),
                new HardLayout().build(), new HardLayout().build(new Random(42)))) {
            assertFalse(board.hasPieces());
            assertEquals(361, squares(board).size());
            assertEquals(4, count(board, SquareType.START));
            assertEquals(12, count(board, SquareType.ARROW));
            assertEquals(12, count(board, SquareType.PROTECTED));
            assertEquals(9, count(board, SquareType.QUESTION));
            assertEquals(3, count(board, SquareType.SURPRISE));
        }
    }

    @Test
    void definesAll361CoordinatesAndExactly52Plus64Plus72CommonSquares() {
        Board board = Board.createHard(new Random(42));
        int inner = 0, middle = 0, outer = 0, active = 0;
        for (Square square : squares(board)) {
            Position position = square.position();
            assertSame(square, board.squareAt(position));
            assertNotNull(square.type());
            assertNotNull(square.status());
            assertNotNull(square.associatedColor());
            if (onInnerPath(position)) inner++;
            if (onPerimeter(position, 1, 17)) middle++;
            if (onPerimeter(position, 0, 18)) outer++;
            if (onCommonPath(position)) {
                assertEquals(SquareStatus.ACTIVE, square.status());
                assertTrue(List.of(SquareType.NORMAL, SquareType.START, SquareType.ARROW,
                        SquareType.PROTECTED, SquareType.QUESTION, SquareType.SURPRISE).contains(square.type()));
            } else {
                assertTrue(List.of(SquareType.EMPTY, SquareType.CASTLE,
                        SquareType.HOME_PATH, SquareType.FINISHING).contains(square.type()));
            }
            if (square.status() == SquareStatus.ACTIVE) active++;
            assertTrue(square.pieces().isEmpty());
        }
        assertEquals(52, inner);
        assertEquals(64, middle);
        assertEquals(72, outer);
        assertEquals(188, inner + middle + outer);
        assertEquals(228, active); // 188 common + 20 Home + 4 Finish + 16 Castle slots.
        assertEquals(5, count(board, SquareType.EMPTY));
    }

    @Test
    void startsOccupyTheOuterCornersAndThreeArrowsPerColorPointInwardInOrder() {
        Board board = Board.createHard(new Random(42));
        var starts = Map.of(PlayerColor.GREEN, new Position(0, 0),
                PlayerColor.YELLOW, new Position(0, 18), PlayerColor.BLUE, new Position(18, 18),
                PlayerColor.RED, new Position(18, 0));
        var arrows = Map.of(PlayerColor.GREEN, List.of(new Position(7, 0), new Position(8, 1), new Position(9, 2)),
                PlayerColor.YELLOW, List.of(new Position(0, 11), new Position(1, 10), new Position(2, 9)),
                PlayerColor.BLUE, List.of(new Position(11, 18), new Position(10, 17), new Position(9, 16)),
                PlayerColor.RED, List.of(new Position(18, 7), new Position(17, 8), new Position(16, 9)));
        for (PlayerColor color : PlayerColor.values()) {
            assertEquals(starts.get(color), board.startFor(color));
            assertEquals(arrows.get(color), board.arrowsFor(color));
            assertEquals(arrows.get(color).getLast(), board.arrowFor(color));
            for (Position position : arrows.get(color)) {
                Square square = board.squareAt(position);
                assertEquals(SquareType.ARROW, square.type());
                assertEquals(SquareColor.fromPlayerColor(color), square.associatedColor());
            }
            assertEquals(SquareColor.fromPlayerColor(color),
                    board.squareAt(starts.get(color)).associatedColor());
            assertThrows(UnsupportedOperationException.class, () -> board.arrowsFor(color).clear());
        }
    }

    @Test
    void formerEasyAndMediumStartsBecomeNeutralEligibleSharedSquares() {
        Board board = Board.createHard(new Random(42));
        for (Position oldStart : List.of(new Position(8, 3), new Position(3, 10),
                new Position(10, 15), new Position(15, 8), new Position(1, 1),
                new Position(1, 17), new Position(17, 17), new Position(17, 1))) {
            Square square = board.squareAt(oldStart);
            assertEquals(SquareStatus.ACTIVE, square.status());
            assertEquals(SquareColor.NEUTRAL, square.associatedColor());
            assertTrue(square.type() == SquareType.NORMAL || special(square));
        }
    }

    @Test
    void castlesHomePathsFinishesAndUnusedCentralCellsKeepTheirExistingDefinitions() {
        Board board = Board.createHard(new Random(42));
        Board medium = Board.createMedium(new Random(42));
        for (Square expected : squares(medium)) {
            if (onCommonPath(expected.position())) continue;
            Square actual = board.squareAt(expected.position());
            assertEquals(expected.type(), actual.type());
            assertEquals(expected.status(), actual.status());
            assertEquals(expected.associatedColor(), actual.associatedColor());
            assertNull(actual.questionDifficulty());
        }
        for (PlayerColor color : PlayerColor.values()) {
            var owned = squares(board).stream()
                    .filter(s -> s.associatedColor() == SquareColor.fromPlayerColor(color)).toList();
            assertEquals(36, owned.stream().filter(s -> s.type() == SquareType.CASTLE).count());
            assertEquals(4, owned.stream().filter(s -> s.type() == SquareType.CASTLE
                    && s.status() == SquareStatus.ACTIVE).count());
            assertEquals(32, owned.stream().filter(s -> s.type() == SquareType.CASTLE
                    && s.status() == SquareStatus.INACTIVE).count());
            assertEquals(5, owned.stream().filter(s -> s.type() == SquareType.HOME_PATH).count());
            assertEquals(1, owned.stream().filter(s -> s.type() == SquareType.FINISHING).count());
        }
    }

    @Test
    void exactSpecialCountsAndAllDifficultyLevelsUse24DistinctLegalCellsAcross100Seeds() {
        for (int seed = 0; seed < 100; seed++) {
            Board board = Board.createHard(new Random(seed));
            var all = squares(board);
            var selected = all.stream().filter(this::special).toList();
            assertEquals(24, selected.size());
            assertEquals(24, new HashSet<>(selected.stream().map(Square::position).toList()).size());
            assertEquals(12, count(board, SquareType.PROTECTED));
            assertEquals(9, count(board, SquareType.QUESTION));
            assertEquals(3, count(board, SquareType.SURPRISE));
            assertEquals(148, count(board, SquareType.NORMAL));
            assertEquals(4, count(board, SquareType.START));
            assertEquals(12, count(board, SquareType.ARROW));
            for (QuestionDifficulty difficulty : QuestionDifficulty.values()) {
                assertEquals(3, selected.stream().filter(s -> s.questionDifficulty() == difficulty).count());
            }
            for (Square square : selected) {
                assertTrue(onCommonPath(square.position()), "Special square outside shared paths");
                assertEquals(SquareStatus.ACTIVE, square.status());
                assertEquals(SquareColor.NEUTRAL, square.associatedColor());
                assertEquals(square.type() == SquareType.QUESTION, square.questionDifficulty() != null);
            }
        }
    }

    @Test
    void equalSeedsReproduceDefinitionsAndDifferentSeedsChangeSpecialPlacement() {
        assertEquals(definitions(Board.createHard(new Random(42))),
                definitions(Board.createHard(new Random(42))));
        assertNotEquals(definitions(Board.createHard(new Random(42))),
                definitions(Board.createHard(new Random(43))));
    }

    @Test
    void adjacentSpecialsAndAllEligibleTopEdgeCellsCanBeSelectedWithoutRegionalQuotas() {
        Board board = Board.createHard(new Random() {
            @Override public int nextInt(int bound) { return 0; }
        });
        assertTrue(special(board.squareAt(new Position(0, 1))));
        assertTrue(special(board.squareAt(new Position(0, 2))));
        assertEquals(16, squares(board).stream().filter(this::special)
                .filter(s -> s.position().row() == 0).count());
        assertEquals(SquareType.ARROW, board.squareAt(new Position(0, 11)).type());
        assertEquals(24, squares(board).stream().filter(this::special).count());
    }

    @Test
    void lastCandidateCanBeSelectedRepeatedlyWithoutOverlapOrOutOfBounds() {
        Board board = Board.createHard(new Random() {
            @Override public int nextInt(int bound) { return bound - 1; }
        });
        assertTrue(special(board.squareAt(new Position(18, 17))));
        assertEquals(24, squares(board).stream().filter(this::special).count());
        assertEquals(12, count(board, SquareType.PROTECTED));
        assertEquals(9, count(board, SquareType.QUESTION));
        assertEquals(3, count(board, SquareType.SURPRISE));
    }

    @Test
    void protectionUsesSquareTypeForAllHardSquares() {
        Board board = Board.createHard(new Random(42));
        MoveRules rules = new MoveRules();
        for (Square square : squares(board)) {
            boolean expected = List.of(SquareType.PROTECTED, SquareType.START,
                    SquareType.SURPRISE, SquareType.FINISHING).contains(square.type());
            assertEquals(expected, rules.isProtectedFromCapture(square));
        }
        assertEquals(23, squares(board).stream().filter(rules::isProtectedFromCapture).count());
    }

    @Test
    void allTwoThreeAndFourColorCombinationsHaveFourUsableCastleSlotsWithoutChangingTheLayout() {
        List<PlayerColor> colors = List.of(PlayerColor.GREEN, PlayerColor.YELLOW, PlayerColor.BLUE, PlayerColor.RED);
        var expected = definitions(Board.createHard(new Random(42)));
        for (int mask = 0; mask < 16; mask++) {
            if (Integer.bitCount(mask) < 2) continue;
            Board board = Board.createHard(new Random(42));
            for (int index = 0; index < colors.size(); index++) {
                if ((mask & (1 << index)) == 0) continue;
                PlayerColor color = colors.get(index);
                var slots = squares(board).stream().filter(s -> s.type() == SquareType.CASTLE
                        && s.status() == SquareStatus.ACTIVE
                        && s.associatedColor() == SquareColor.fromPlayerColor(color)).toList();
                assertEquals(4, slots.size());
                for (int number = 1; number <= 4; number++) {
                    board.placePiece(new Piece(color, number), slots.get(number - 1).position());
                }
            }
            assertEquals(Integer.bitCount(mask) * 4, board.occupancy().values().stream().mapToInt(List::size).sum());
            assertEquals(expected, definitions(board));
        }
    }

    @Test
    void reusingHardLayoutPreservesPreviousDefinitionsAndKeepsOccupancyIndependent() {
        BoardLayout layout = new HardLayout();
        Board first = layout.build(new Random(42));
        var original = definitions(first);
        Piece piece = new Piece(PlayerColor.GREEN, 1);
        Position start = first.startFor(PlayerColor.GREEN);
        first.placePiece(piece, start);
        Board second = layout.build(new Random(43));
        assertEquals(original, definitions(first));
        assertEquals(List.of(piece), first.piecesAt(start));
        assertFalse(second.hasPieces());
        assertNotSame(first.squareAt(start), second.squareAt(start));
        second.placePiece(piece, start);
        first.removePiece(piece, start);
        assertEquals(List.of(piece), second.piecesAt(start));
    }

    @Test
    void nullRandomIsRejectedByTheSharedConstructionContract() {
        assertThrows(NullPointerException.class, () -> Board.createHard(null));
        assertThrows(NullPointerException.class, () -> new HardLayout().build(null));
    }
}
