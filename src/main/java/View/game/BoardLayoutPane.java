package View.game;

import java.util.function.Consumer;

import javafx.scene.Node;
import javafx.scene.layout.Region;

/**
 * Arranges the parts of the game screen so the whole board is always visible (UI-016): the bar at
 * the top, the board, and the side panel's dice, messages and Main Menu button.
 * <p>
 * There are three {@linkplain Arrangement arrangements}, chosen only from the window's size and the
 * board's grid, so the screen never rearranges itself while a turn is played. When the room runs
 * out the messages give way first; they scroll. This class only places nodes; what they show is up
 * to {@link BoardView}.
 */
final class BoardLayoutPane extends Region {

    /** Where the side panel goes. */
    enum Arrangement {
        /** Full-size panel beside the board: the usual window. */
        BESIDE,
        /** Narrow, compact panel beside the board: a small window. */
        SLIM,
        /** Compact panel under the board: a tall, narrow window. */
        BELOW;

        /** Whether the dice and the Main Menu button use their compact form. */
        boolean isCompact() {
            return this != BESIDE;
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

    private static final double SIDE_WIDTH = 250;
    // The panel beside the board at full size, with every line a turn can show
    private static final double SIDE_HEIGHT = 490;
    private static final double SLIM_WIDTH = 160;
    // The narrowest panel in which both dice names still show whole
    private static final double MIN_SLIM_WIDTH = 136;
    private static final double BELOW_HEIGHT = 236;
    private static final double BELOW_DICE_WIDTH = 230;

    private static final double PADDING = 16;
    private static final double COMPACT_PADDING = 8;
    private static final double GAP = 12;
    private static final double SIDE_GAP = 16;
    private static final double COMPACT_GAP = 8;
    private static final double BAR_HEIGHT = 60;
    private static final double COMPACT_BAR_HEIGHT = 52;

    private final Region bar;
    private final Region board;
    private final Region dice;
    private final Region messages;
    private final Region menuButton;
    private final Consumer<Arrangement> onArranged;
    private int gridSize = 1;
    private Plan plan;

    /**
     * @param onArranged told the arrangement whenever it changes, so the parts can switch between
     *                   their full and compact forms
     */
    BoardLayoutPane(Region bar, Region board, Region dice, Region messages, Region menuButton,
                    Consumer<Arrangement> onArranged) {
        this.bar = bar;
        this.board = board;
        this.dice = dice;
        this.messages = messages;
        this.menuButton = menuButton;
        this.onArranged = onArranged;
        // Also the order in which Tab visits them
        getChildren().addAll(bar, board, dice, messages, menuButton);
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
     * Chooses the arrangement for a window: the full-size panel if it and a readable board both fit;
     * otherwise whichever compact arrangement leaves the larger board.
     */
    static Plan plan(double width, double height, int gridSize) {
        double readableBoard = gridSize * MIN_CELL;
        double roomHigh = height - 2 * PADDING - BAR_HEIGHT - GAP;
        double beside = Math.min(width - 2 * PADDING - SIDE_GAP - SIDE_WIDTH, roomHigh);
        if (roomHigh >= SIDE_HEIGHT && beside >= readableBoard) {
            return new Plan(Arrangement.BESIDE, beside, SIDE_WIDTH);
        }

        double compactWide = width - 2 * COMPACT_PADDING;
        double compactHigh = height - 2 * COMPACT_PADDING - COMPACT_BAR_HEIGHT - COMPACT_GAP;
        // The panel takes the width the board cannot use, and gives some back to a board that is
        // still too small to read
        double forBoardAndSide = compactWide - COMPACT_GAP;
        double sideWidth = clamp(forBoardAndSide - compactHigh, SLIM_WIDTH, SIDE_WIDTH);
        if (forBoardAndSide - sideWidth < readableBoard) {
            sideWidth = clamp(forBoardAndSide - readableBoard, MIN_SLIM_WIDTH, sideWidth);
        }
        double slim = Math.min(forBoardAndSide - sideWidth, compactHigh);
        double below = Math.min(compactWide, compactHigh - COMPACT_GAP - BELOW_HEIGHT);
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
        boolean compact = plan.arrangement().isCompact();
        double padding = compact ? COMPACT_PADDING : PADDING;
        double gap = compact ? COMPACT_GAP : GAP;
        double barHeight = compact ? COMPACT_BAR_HEIGHT : BAR_HEIGHT;
        double boardSize = plan.boardSize();
        double top = padding + barHeight + gap;
        double roomHigh = getHeight() - padding - top;

        if (plan.arrangement() == Arrangement.BELOW) {
            double wide = getWidth() - 2 * padding;
            place(bar, padding, padding, wide, barHeight);
            double boardRoom = roomHigh - gap - BELOW_HEIGHT;
            place(board, (getWidth() - boardSize) / 2, top + (boardRoom - boardSize) / 2, boardSize, boardSize);
            double panelTop = getHeight() - padding - BELOW_HEIGHT;
            place(dice, padding, panelTop, BELOW_DICE_WIDTH, BELOW_HEIGHT);
            double messagesLeft = padding + BELOW_DICE_WIDTH + gap;
            stack(messagesLeft, panelTop, getWidth() - padding - messagesLeft, BELOW_HEIGHT, gap, true);
            return;
        }

        // Beside each other and centred, the bar as wide as both
        double sideGap = compact ? COMPACT_GAP : SIDE_GAP;
        double wide = boardSize + sideGap + plan.sideWidth();
        double left = (getWidth() - wide) / 2;
        place(bar, left, padding, wide, barHeight);
        place(board, left, top + (roomHigh - boardSize) / 2, boardSize, boardSize);
        double sideLeft = left + boardSize + sideGap;
        double sideGapHigh = compact ? COMPACT_GAP : SIDE_GAP;
        double diceHeight = Math.min(roomHigh, dice.prefHeight(plan.sideWidth()));
        place(dice, sideLeft, top, plan.sideWidth(), diceHeight);
        double below = top + diceHeight + sideGapHigh;
        stack(sideLeft, below, plan.sideWidth(), top + roomHigh - below, sideGapHigh, false);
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
