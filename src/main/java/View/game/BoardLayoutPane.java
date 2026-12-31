package View.game;

import java.util.function.Consumer;

import javafx.scene.Node;
import javafx.scene.layout.Region;

/**
 * Arranges the parts of the game screen so the whole board is always visible (UI-016): the bar at
 * the top, the board, and the side panel's dice, messages and Main Menu button, with Master Sloth in the
 * free space to the right of them.
 * <p>
 * There are four {@linkplain Arrangement arrangements}, chosen only from the window's size and the
 * board's grid, so the screen never rearranges itself while a turn is played. When the room runs
 * out the messages give way first; they scroll. This class only places nodes; what they show is up
 * to {@link BoardView}.
 */
final class BoardLayoutPane extends Region {

    /** Where the side panel goes. */
    enum Arrangement {
        /** Wide panel with larger controls beside the board: a large window. */
        LARGE(PanelSize.LARGE),
        /** Panel beside the board: the usual window. */
        BESIDE(PanelSize.REGULAR),
        /** Narrow, compact panel beside the board: a small window. */
        SLIM(PanelSize.COMPACT),
        /** Compact panel under the board: a tall, narrow window. */
        BELOW(PanelSize.COMPACT);

        private final PanelSize panelSize;

        Arrangement(PanelSize panelSize) {
            this.panelSize = panelSize;
        }

        PanelSize panelSize() {
            return panelSize;
        }
    }

    /**
     * An arrangement with its sizes.
     *
     * @param boardSize width and height of the board
     * @param sideWidth width of the panel beside the board; 0 when it is below
     */
    record Plan(Arrangement arrangement, double boardSize, double sideWidth) {
    }

    // The board does not get smaller than this per square while another arrangement or a narrower
    // panel can still prevent it
    static final double MIN_CELL = 17;

    // A roomier arrangement may cost the board this part of its size, and no more. Without the limit
    // the board would shrink suddenly while the window grows.
    static final double MAX_BOARD_LOSS = 0.06;

    // For each of the two larger panels: its width, and its height with every line a turn can show.
    // The large panel widens with the board.
    private static final double MIN_LARGE_SIDE_WIDTH = 360;
    private static final double MAX_LARGE_SIDE_WIDTH = 480;
    private static final double LARGE_SIDE_PART = 0.38;
    private static final double LARGE_SIDE_HEIGHT = 780;
    private static final double SIDE_WIDTH = 250;
    private static final double SIDE_HEIGHT = 490;
    private static final double SLIM_WIDTH = 160;
    // The narrowest panel in which both dice names still show whole
    private static final double MIN_SLIM_WIDTH = 136;
    private static final double BELOW_HEIGHT = 236;
    private static final double BELOW_DICE_WIDTH = 230;
    // Master Sloth, whose size depends only on the window
    private static final double SLOTH_PART_OF_BOARD = 0.4;
    private static final double MIN_SLOTH_WIDTH = 60;
    private static final double MAX_SLOTH_WIDTH = 250;

    /**
     * The space around and between the parts.
     *
     * @param padding   around everything
     * @param barHeight height of the bar at the top
     * @param gap       under the bar
     * @param sideGap   between the board and the panel, and between the parts of the panel
     */
    private record Spacing(double padding, double barHeight, double gap, double sideGap) {

        private static final Spacing LARGE = new Spacing(24, 84, 16, 24);
        private static final Spacing REGULAR = new Spacing(16, 60, 12, 16);
        private static final Spacing COMPACT = new Spacing(8, 52, 8, 8);

        private static Spacing of(PanelSize size) {
            return switch (size) {
                case LARGE -> LARGE;
                case REGULAR -> REGULAR;
                case COMPACT -> COMPACT;
            };
        }

        /** What is left of the window's height under the bar. */
        private double roomHigh(double height) {
            return height - 2 * padding - barHeight - gap;
        }

        /** The width left for a board with a panel beside it. */
        private double roomWide(double width, double sideWidth) {
            return width - 2 * padding - sideGap - sideWidth;
        }
    }

    private final Region bar;
    private final Region board;
    private final Region dice;
    private final Region messages;
    private final Region menuButton;
    private final Region sloth;
    private final Consumer<Arrangement> onArranged;
    private int gridSize = 1;
    private Plan plan;

    /**
     * @param onArranged told the arrangement whenever it changes, so the parts can switch between
     *                   their full and compact forms
     */
    BoardLayoutPane(Region bar, Region board, Region dice, Region messages, Region menuButton,
                    Region sloth, Consumer<Arrangement> onArranged) {
        this.bar = bar;
        this.board = board;
        this.dice = dice;
        this.messages = messages;
        this.menuButton = menuButton;
        this.sloth = sloth;
        this.onArranged = onArranged;
        // Also the order in which Tab visits them
        getChildren().addAll(bar, board, dice, messages, menuButton, sloth);
    }

    /** Sets the rows and columns of the board, which decide how small it may get. */
    void setGridSize(int gridSize) {
        this.gridSize = gridSize;
        updatePlan();
        requestLayout();
    }

    @Override
    public void resize(double width, double height) {
        super.resize(width, height);
        // Before the styles and the layout of this frame, so a new arrangement shows at once
        updatePlan();
    }

    private void updatePlan() {
        if (getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        Arrangement before = plan == null ? null : plan.arrangement();
        plan = plan(getWidth(), getHeight(), gridSize);
        if (plan.arrangement() != before) {
            onArranged.accept(plan.arrangement());
        }
    }

    /**
     * Chooses the arrangement for a window: the largest panel that fits and costs the board almost
     * nothing; otherwise whichever compact arrangement leaves the larger board.
     */
    static Plan plan(double width, double height, int gridSize) {
        Plan compact = compactPlan(width, height, gridSize);
        double beside = boardBeside(Spacing.REGULAR, width, height, SIDE_WIDTH, SIDE_HEIGHT);
        if (beside < gridSize * MIN_CELL || beside < compact.boardSize() * (1 - MAX_BOARD_LOSS)) {
            return compact;
        }
        double largeSide = clamp(Spacing.LARGE.roomHigh(height) * LARGE_SIDE_PART,
                MIN_LARGE_SIDE_WIDTH, MAX_LARGE_SIDE_WIDTH);
        double large = boardBeside(Spacing.LARGE, width, height, largeSide, LARGE_SIDE_HEIGHT);
        return large < beside * (1 - MAX_BOARD_LOSS)
                ? new Plan(Arrangement.BESIDE, beside, SIDE_WIDTH)
                : new Plan(Arrangement.LARGE, large, largeSide);
    }

    /** The board next to a panel of this size, or 0 if the window is too low for the panel. */
    private static double boardBeside(Spacing spacing, double width, double height, double sideWidth,
                                      double sideHeight) {
        double roomHigh = spacing.roomHigh(height);
        return roomHigh < sideHeight ? 0 : Math.max(0, Math.min(spacing.roomWide(width, sideWidth), roomHigh));
    }

    private static Plan compactPlan(double width, double height, int gridSize) {
        Spacing spacing = Spacing.COMPACT;
        double readableBoard = gridSize * MIN_CELL;
        double roomHigh = spacing.roomHigh(height);
        // The panel takes the width the board cannot use, and gives some back to a board that is
        // still too small to read
        double forBoardAndSide = spacing.roomWide(width, 0);
        double sideWidth = clamp(forBoardAndSide - roomHigh, SLIM_WIDTH, SIDE_WIDTH);
        if (forBoardAndSide - sideWidth < readableBoard) {
            sideWidth = clamp(forBoardAndSide - readableBoard, MIN_SLIM_WIDTH, sideWidth);
        }
        double slim = Math.min(forBoardAndSide - sideWidth, roomHigh);
        double below = Math.min(width - 2 * spacing.padding(), roomHigh - spacing.gap() - BELOW_HEIGHT);
        return below > slim
                ? new Plan(Arrangement.BELOW, Math.max(0, below), 0)
                : new Plan(Arrangement.SLIM, Math.max(0, slim), sideWidth);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    protected void layoutChildren() {
        if (plan == null) {
            return;
        }
        Spacing spacing = Spacing.of(plan.arrangement().panelSize());
        double padding = spacing.padding();
        double gap = spacing.gap();
        double barHeight = spacing.barHeight();
        double boardSize = plan.boardSize();
        double top = padding + barHeight + gap;
        double roomHigh = spacing.roomHigh(getHeight());

        if (plan.arrangement() == Arrangement.BELOW) {
            double wide = getWidth() - 2 * padding;
            place(bar, padding, padding, wide, barHeight);
            double boardRoom = roomHigh - gap - BELOW_HEIGHT;
            place(board, (getWidth() - boardSize) / 2, top + (boardRoom - boardSize) / 2, boardSize, boardSize);
            double panelTop = getHeight() - padding - BELOW_HEIGHT;
            place(dice, padding, panelTop, BELOW_DICE_WIDTH, BELOW_HEIGHT);
            double messagesLeft = padding + BELOW_DICE_WIDTH + gap;
            stack(messagesLeft, panelTop, getWidth() - padding - messagesLeft, BELOW_HEIGHT, gap, true);
            sloth.setVisible(false);
            return;
        }

        // Beside each other and centred, the bar as wide as both
        double sideGap = spacing.sideGap();
        double wide = boardSize + sideGap + plan.sideWidth();
        double left = (getWidth() - wide) / 2;
        place(bar, left, padding, wide, barHeight);
        place(board, left, top + (roomHigh - boardSize) / 2, boardSize, boardSize);
        double sideLeft = left + boardSize + sideGap;
        double diceHeight = Math.min(roomHigh, dice.prefHeight(plan.sideWidth()));
        place(dice, sideLeft, top, plan.sideWidth(), diceHeight);
        double below = top + diceHeight + sideGap;
        stack(sideLeft, below, plan.sideWidth(), top + roomHigh - below, sideGap, false);

        double slothWidth = Math.min(left - gap - padding, MAX_SLOTH_WIDTH);
        double slothHeight = boardSize * SLOTH_PART_OF_BOARD;
        sloth.setVisible(slothWidth >= MIN_SLOTH_WIDTH);
        place(sloth, left + wide + gap, top + roomHigh - slothHeight, slothWidth, slothHeight);
    }

    /**
     * The messages with the Main Menu button under them. The button keeps its height; the messages
     * take what they need of the rest, or all of it when {@code fill} is set.
     */
    private void stack(double x, double y, double width, double height, double gap, boolean fill) {
        double buttonHeight = menuButton.prefHeight(width);
        double room = Math.max(0, height - gap - buttonHeight);
        double messagesHeight = fill ? room : Math.min(room, messages.prefHeight(width));
        place(messages, x, y, width, messagesHeight);
        place(menuButton, x, y + messagesHeight + gap, width, buttonHeight);
    }

    /**
     * Puts {@code node} on whole pixels, so its text and edges stay sharp. Gives it exactly this
     * size: a node's own minimum, such as the board as it was last drawn, must not hold it larger.
     */
    private void place(Node node, double x, double y, double width, double height) {
        node.resizeRelocate(snapPositionX(x), snapPositionY(y), Math.floor(width), Math.floor(height));
    }
}
