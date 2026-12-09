package Model.board;

import Model.dice.DiceRoll;
import Model.game.MoveGenerator;
import Model.game.MoveRules;
import Model.player.Piece;
import Model.player.PlayerColor;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HardPlayerRouteTest {
    private final Map<PlayerColor, PlayerRoute> routes = PlayerRouteFactory.createHard();
    private final MoveGenerator generator = new MoveGenerator(routes);
    private final MoveRules rules = new MoveRules();

    private boolean onRing(Position p, int min, int max) {
        return p.row() >= min && p.row() <= max && p.column() >= min && p.column() <= max
                && (p.row() == min || p.row() == max || p.column() == min || p.column() == max);
    }

    private Position rotate(Position p, int times) {
        for (int i = 0; i < times; i++) p = new Position(p.column(), 18 - p.row());
        return p;
    }

    private final List<PlayerColor> clockwiseColors = List.of(
            PlayerColor.GREEN, PlayerColor.YELLOW, PlayerColor.BLUE, PlayerColor.RED);

    @Test
    void allFourRoutesAreUniqueActiveAndEndOnlyInTheirOwnHomeAndFinish() {
        Board board = Board.createHard(new Random(42));
        assertEquals(Set.of(PlayerColor.values()), routes.keySet());
        var finishes = Map.of(PlayerColor.GREEN, new Position(9, 8),
                PlayerColor.YELLOW, new Position(8, 9), PlayerColor.BLUE, new Position(9, 10),
                PlayerColor.RED, new Position(10, 9));
        for (PlayerColor color : PlayerColor.values()) {
            PlayerRoute route = routes.get(color);
            assertEquals(color, route.color());
            assertEquals(board.startFor(color), route.start());
            assertEquals(finishes.get(color), route.finish());
            assertEquals(188, route.size());
            assertEquals(188, new HashSet<>(route.positions()).size());
            for (int i = 0; i < route.size(); i++) {
                Square square = board.squareAt(route.positions().get(i));
                assertTrue(board.isActive(square.position()), color + ": " + square.position());
                assertNotEquals(SquareType.CASTLE, square.type());
                assertNotEquals(SquareType.EMPTY, square.type());
                if (i >= 182) {
                    assertEquals(SquareColor.fromPlayerColor(color), square.associatedColor());
                    assertEquals(i == 187 ? SquareType.FINISHING : SquareType.HOME_PATH, square.type());
                } else {
                    assertNotEquals(SquareType.HOME_PATH, square.type());
                    assertNotEquals(SquareType.FINISHING, square.type());
                }
            }
        }
    }

    @Test
    void outerSegmentIsFollowedByTheEntireMiddleRingThenTheEntireInnerPath() {
        for (PlayerRoute route : routes.values()) {
            var path = route.positions();
            assertTrue(path.subList(0, 66).stream().allMatch(p -> onRing(p, 0, 18)));
            assertTrue(path.subList(66, 130).stream().allMatch(p -> onRing(p, 1, 17)));
            assertEquals(64, new HashSet<>(path.subList(66, 130)).size());
            assertTrue(path.subList(130, 182).stream().allMatch(p -> p.row() >= 2 && p.row() <= 16
                    && p.column() >= 2 && p.column() <= 16));
            assertEquals(52, new HashSet<>(path.subList(130, 182)).size());
        }
    }

    @Test
    void eachOwnArrowUsesTheCorrectAdjacentEntryWithoutSkippingAMiddleCircuit() {
        Board board = Board.createHard(new Random(42));
        for (int rotation = 0; rotation < 4; rotation++) {
            PlayerColor color = clockwiseColors.get(rotation);
            var path = routes.get(color).positions();
            assertEquals(board.arrowsFor(color), List.of(path.get(65), path.get(129), path.get(181)));
            assertEquals(rotate(new Position(7, 0), rotation), path.get(65));
            assertEquals(rotate(new Position(7, 1), rotation), path.get(66));
            assertEquals(rotate(new Position(6, 1), rotation), path.get(67));
            assertEquals(rotate(new Position(8, 1), rotation), path.get(129));
            assertEquals(rotate(new Position(8, 2), rotation), path.get(130));
            assertEquals(rotate(new Position(9, 2), rotation), path.get(181));
            assertEquals(rotate(new Position(9, 3), rotation), path.get(182));
        }
    }

    @Test
    void onlyTheFourEstablishedInnerCornerDiagonalsOccurAndEveryOtherStepIsAdjacent() {
        Set<List<Position>> expected = Set.of(
                List.of(new Position(8, 7), new Position(7, 8)),
                List.of(new Position(7, 10), new Position(8, 11)),
                List.of(new Position(10, 11), new Position(11, 10)),
                List.of(new Position(11, 8), new Position(10, 7)));
        for (PlayerRoute route : routes.values()) {
            Set<List<Position>> diagonals = new HashSet<>();
            for (int i = 1; i < route.size(); i++) {
                Position from = route.positions().get(i - 1), to = route.positions().get(i);
                int dr = Math.abs(to.row() - from.row()), dc = Math.abs(to.column() - from.column());
                if (dr == 1 && dc == 1) diagonals.add(List.of(from, to));
                else assertEquals(1, dr + dc, "Unexpected jump: " + from + " -> " + to);
            }
            assertEquals(expected, diagonals);
        }
    }

    @Test
    void allNineOpponentArrowsPerRouteArePassedClockwiseWithoutTurningInward() {
        List<List<Position>> greenSuccessors = List.of(
                List.of(new Position(0, 11), new Position(0, 12)),
                List.of(new Position(11, 18), new Position(12, 18)),
                List.of(new Position(18, 7), new Position(18, 6)),
                List.of(new Position(1, 10), new Position(1, 11)),
                List.of(new Position(10, 17), new Position(11, 17)),
                List.of(new Position(17, 8), new Position(17, 7)),
                List.of(new Position(2, 9), new Position(2, 10)),
                List.of(new Position(9, 16), new Position(10, 16)),
                List.of(new Position(16, 9), new Position(16, 8)));
        for (int rotation = 0; rotation < 4; rotation++) {
            var path = routes.get(clockwiseColors.get(rotation)).positions();
            for (var pair : greenSuccessors) {
                Position arrow = rotate(pair.getFirst(), rotation);
                int index = path.indexOf(arrow);
                assertTrue(index >= 0, "Missing opponent arrow " + arrow);
                assertEquals(rotate(pair.getLast(), rotation), path.get(index + 1));
            }
        }
    }

    @Test
    void forwardMovesCrossAllThreeArrowTransitionsUsingExistingRules() {
        for (PlayerColor color : PlayerColor.values()) {
            var path = routes.get(color).positions();
            for (int index : new int[]{64, 128, 180}) {
                Board board = Board.createHard(new Random(42));
                Piece piece = new Piece(color, 1);
                board.placePiece(piece, path.get(index));
                var move = generator.generate(board, color, 3).getFirst();
                assertEquals(path.get(index), move.source());
                assertEquals(path.subList(index + 1, index + 4), move.path());
                assertTrue(rules.isLegalMove(board, piece, move.source(), move.path()));
            }
        }
    }

    @Test
    void backwardEffectsReverseTheSameThreeTransitionsAndStopAtStart() {
        for (PlayerColor color : PlayerColor.values()) {
            var path = routes.get(color).positions();
            for (int index : new int[]{67, 131, 183, 1}) {
                Board board = Board.createHard(new Random(42));
                Piece piece = new Piece(color, 1);
                board.placePiece(piece, path.get(index));
                var move = generator.generateBackward(board, piece, 3).orElseThrow();
                var expected = new java.util.ArrayList<Position>();
                for (int i = index - 1; i >= Math.max(0, index - 3); i--) expected.add(path.get(i));
                assertEquals(expected, move.path());
                assertEquals(move, rules.legalEventMove(board, move).orElseThrow());
            }
            Board board = Board.createHard(new Random(42));
            Piece piece = new Piece(color, 1);
            board.placePiece(piece, path.getFirst());
            assertTrue(generator.generateBackward(board, piece, 3).isEmpty());
        }
    }

    @Test
    void homeMovementUsesStandardOnlyAndFinishNeedsAnExactDistance() {
        for (PlayerColor color : PlayerColor.values()) {
            Board board = Board.createHard(new Random(42));
            var path = routes.get(color).positions();
            Piece piece = new Piece(color, 1);
            board.placePiece(piece, path.get(182));
            var standardOnly = generator.generate(board, color, new DiceRoll(2, 6, 10)).getFirst();
            assertEquals(path.subList(183, 185), standardOnly.path());
            board.movePiece(piece, path.get(182), path.get(184));
            var finish = generator.generate(board, color, new DiceRoll(3, 6, 15)).getFirst();
            assertEquals(path.getLast(), finish.destination());
            assertTrue(rules.isLegalMove(board, piece, finish.source(), finish.path()));
            assertTrue(generator.generate(board, color, new DiceRoll(4, 1, 0)).isEmpty());
            board.movePiece(piece, path.get(184), path.getLast());
            assertTrue(generator.generate(board, color, 1).isEmpty());
        }
    }

    @Test
    void castleExitUsesStandardSixEvenAtZeroDistanceAndTargetsTheHardStart() {
        for (PlayerColor color : PlayerColor.values()) {
            Board board = Board.createHard(new Random(42));
            Piece piece = new Piece(color, 1);
            Position castle = null;
            for (int row = 0; row < Board.STORAGE_SIZE && castle == null; row++) {
                for (int column = 0; column < Board.STORAGE_SIZE; column++) {
                    Square square = board.squareAt(new Position(row, column));
                    if (square.type() == SquareType.CASTLE && square.status() == SquareStatus.ACTIVE
                            && square.associatedColor() == SquareColor.fromPlayerColor(color)) {
                        castle = square.position(); break;
                    }
                }
            }
            assertNotNull(castle);
            board.placePiece(piece, castle);
            assertTrue(generator.generate(board, color, new DiceRoll(3, 3, 6)).isEmpty());
            var exit = generator.generate(board, color, new DiceRoll(6, 1, 0)).getFirst();
            assertEquals(List.of(board.startFor(color)), exit.path());
            assertEquals(List.of(exit), rules.legalMoves(board, List.of(exit)));
            PlayerColor opponent = color == PlayerColor.GREEN ? PlayerColor.RED : PlayerColor.GREEN;
            board.placePiece(new Piece(opponent, 1), exit.destination());
            board.placePiece(new Piece(opponent, 2), exit.destination());
            assertTrue(rules.legalMoves(board, List.of(exit)).isEmpty());
        }
    }

    @Test
    void anOpponentBlockOnAnOwnArrowStopsTheMoveButAnotherFullMoveTakesPriority() {
        for (PlayerColor color : PlayerColor.values()) {
            Board board = Board.createHard(new Random(42));
            var path = routes.get(color).positions();
            Piece approaching = new Piece(color, 1);
            board.placePiece(approaching, path.get(63));
            PlayerColor opponent = color == PlayerColor.GREEN ? PlayerColor.RED : PlayerColor.GREEN;
            board.placePiece(new Piece(opponent, 1), path.get(65));
            board.placePiece(new Piece(opponent, 2), path.get(65));
            var shortened = rules.legalMoves(board, generator.generate(board, color, 3));
            assertEquals(1, shortened.size());
            assertEquals(List.of(path.get(64)), shortened.getFirst().path());
            Piece free = new Piece(color, 2);
            board.placePiece(free, path.getFirst());
            var legal = rules.legalMoves(board, generator.generate(board, color, 3));
            assertEquals(1, legal.size());
            assertEquals(free, legal.getFirst().piece());
            assertEquals(path.subList(1, 4), legal.getFirst().path());
        }
    }

    @Test
    void routesStayFixedAndImmutableForTwoThreeAndFourParticipants() {
        assertThrows(UnsupportedOperationException.class, () -> routes.clear());
        for (PlayerRoute route : routes.values()) {
            assertThrows(UnsupportedOperationException.class, () -> route.positions().clear());
        }
        for (int mask = 0; mask < 16; mask++) {
            if (Integer.bitCount(mask) < 2) continue;
            Board board = Board.createHard(new Random(42));
            for (int i = 0; i < 4; i++) {
                PlayerColor color = clockwiseColors.get(i);
                if ((mask & (1 << i)) == 0) continue;
                for (int number = 1; number <= 4; number++) {
                    board.placePiece(new Piece(color, number), routes.get(color).start());
                }
            }
            for (int i = 0; i < 4; i++) {
                PlayerColor color = clockwiseColors.get(i);
                assertEquals((mask & (1 << i)) == 0 ? 0 : 4,
                        rules.legalMoves(board, generator.generate(board, color, 2)).size());
            }
        }
    }
}
