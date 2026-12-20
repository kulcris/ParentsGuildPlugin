package com.parentsguild.parentsguild;

import java.awt.BorderLayout;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GradientPaint;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.QuadCurve2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.ImageIcon;
import javax.swing.JEditorPane;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JToggleButton;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.SwingConstants;

class ParentsGuildBoardPopup extends JFrame
{
    private static final int PANEL_PADDING = 8;
    private static final int GRID_GAP = 6;
    private static final int HEADER_HEIGHT = 86;
    private static final int MIN_CELL_SIZE = 84;
    private static final Color BACKGROUND = new Color(18, 18, 18);
    private static final Color PANEL_BORDER = new Color(207, 171, 78);
    private static final Color HEADER_COLOR = new Color(240, 232, 210);
    private static final Color TEAM_COLOR = new Color(214, 214, 214);
    private static final Color CELL_DEFAULT = new Color(27, 24, 18);
    private static final Color CELL_BOTTOM = new Color(12, 11, 9);
    private static final Color CELL_BORDER = new Color(76, 67, 44);
    private static final Color TICK_COMPLETE = new Color(73, 224, 100);
    private static final Color TICK_PENDING = new Color(255, 218, 91);
    private static final Color TEXT_COLOR = Color.WHITE;
    private static final Color BUTTON_TEXT = new Color(18, 18, 18);
    private static final int PIECE_IMAGE_SIZE = 16;
    private static final int MAX_PIECE_DISPLAY_SIZE = 32;

    private final ParentsGuildPlugin plugin;
    private final BoardPanel boardPanel;
    private final TileDetailsPanel tileDetailsPanel;
    private final JSplitPane boardAndDetails;
    private final JScrollPane boardScroll;
    private final JButton jumpToTaskButton = new JButton("Current Task");
    private final JToggleButton fitBoardButton = new JToggleButton("Fit Board", true);
    private final JToggleButton showAllPathsButton = new JToggleButton("Show all paths");
    private final javax.swing.JTextArea syncStatus = new javax.swing.JTextArea();
    private final javax.swing.JTextArea metricBaselineWarning = new javax.swing.JTextArea(4, 24);
    private final JButton updateWomButton = new JButton("Update WOM");
    private int sizedRows;
    private boolean detailsOpen;
    private boolean refreshingBoard;
    private Dimension closedMinimumSize;
    private boolean detailsStacked;
    private boolean detailsLayoutInitialized;
    private static final int DETAILS_BREAKPOINT = 820;
    private static final int DETAILS_DRAWER_HEIGHT = 230;

    ParentsGuildBoardPopup(ParentsGuildPlugin plugin)
    {
        super("ParentsGuild Board");
        this.plugin = plugin;
        tileDetailsPanel = new TileDetailsPanel(plugin, this::closeTileDetails);
        boardPanel = new BoardPanel(plugin, this::showTileDetails);
        boardPanel.openNotes = cell -> {
            showTileDetails(cell);
            tileDetailsPanel.openNotes(cell, boardPanel);
        };
        boardScroll = new JScrollPane(boardPanel);
        boardScroll.setBorder(null);
        boardScroll.getViewport().setBackground(BACKGROUND);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout());
        add(buildToolbar(), BorderLayout.NORTH);
        boardAndDetails = new JSplitPane(
            JSplitPane.HORIZONTAL_SPLIT,
            boardScroll,
            null
        )
        {
            @Override public void doLayout()
            {
                updateDetailsLayout();
                if (detailsOpen && getRightComponent() != null)
                {
                    final int maximum = detailsStacked
                        ? getHeight() - getInsets().bottom - getDividerSize() - getRightComponent().getMinimumSize().height
                        : getWidth() - getInsets().right - getDividerSize() - getRightComponent().getMinimumSize().width;
                    final int minimum = detailsStacked ? getInsets().top + boardScroll.getMinimumSize().height
                        : getInsets().left + boardScroll.getMinimumSize().width;
                    final int divider = Math.max(minimum, Math.min(getDividerLocation(), maximum));
                    if (divider != getDividerLocation()) setDividerLocation(divider);
                }
                super.doLayout();
            }
        };
        boardAndDetails.setResizeWeight(1D);
        boardAndDetails.setDividerSize(0);
        add(boardAndDetails, BorderLayout.CENTER);
        setLocationByPlatform(true);
        addWindowListener(new WindowAdapter()
        {
            @Override
            public void windowClosing(WindowEvent event)
            {
                plugin.onBingoBoardPopupClosed();
            }

            @Override
            public void windowClosed(WindowEvent event)
            {
                plugin.onBingoBoardPopupClosed();
            }
        });
    }

    private static JPanel toolbarGroup()
    {
        return new JPanel(new ParentsGuildWrapLayout())
        {
            @Override public Dimension getPreferredSize()
            {
                final java.awt.Container parent = getParent();
                if (parent != null && parent.getWidth() > 0)
                {
                    final java.awt.Insets insets = parent.getInsets();
                    final int gap = parent.getLayout() instanceof java.awt.FlowLayout
                        ? ((java.awt.FlowLayout) parent.getLayout()).getHgap() * 2 : 0;
                    final int available = Math.max(1, parent.getWidth() - insets.left - insets.right - gap);
                    return ((ParentsGuildWrapLayout) getLayout()).preferredLayoutSize(this, available);
                }
                return super.getPreferredSize();
            }
        };
    }

    private JPanel buildToolbar()
    {
        final JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 8));
        toolbar.setBackground(ParentsGuildUi.BACKGROUND);
        syncStatus.setEditable(false);
        syncStatus.setLineWrap(true);
        syncStatus.setWrapStyleWord(true);
        syncStatus.setRows(1);
        syncStatus.setBackground(ParentsGuildUi.BACKGROUND);
        syncStatus.setForeground(ParentsGuildUi.MUTED);
        final JButton refresh = new JButton("Refresh / Retry");
        refresh.setToolTipText("Refreshes the website board and retries timed-out proof. It does not refresh WOM account progress.");
        refresh.addActionListener(event -> plugin.retryGameSync());
        final JPanel leftButtons = new JPanel(new ParentsGuildWrapLayout());
        leftButtons.setOpaque(false);
        final JPanel syncButtons = toolbarGroup();
        syncButtons.setOpaque(false);
        syncButtons.getAccessibleContext().setAccessibleName("Board synchronization");
        syncButtons.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, ParentsGuildUi.BORDER));
        final JPanel boardButtons = toolbarGroup();
        boardButtons.setOpaque(false);
        boardButtons.getAccessibleContext().setAccessibleName("Board navigation and display");
        leftButtons.add(syncButtons);
        leftButtons.add(boardButtons);
        leftButtons.addComponentListener(new java.awt.event.ComponentAdapter()
        {
            private int measuredWidth;
            @Override public void componentResized(java.awt.event.ComponentEvent event)
            {
                if (measuredWidth != leftButtons.getWidth())
                {
                    measuredWidth = leftButtons.getWidth();
                    toolbar.revalidate();
                }
            }
        });
        syncButtons.add(refresh);
        updateWomButton.setToolTipText(plugin.womUpdateTooltip());
        updateWomButton.addActionListener(event -> plugin.updateWomFromBoard());
        updateWomButton.setEnabled(plugin.canUpdateWomFromBoard());
        syncButtons.add(updateWomButton);
        fitBoardButton.setToolTipText("Fit the entire board in the window. Turn off to scroll at normal tile size.");
        fitBoardButton.addActionListener(event -> {
            boardPanel.setFitToViewport(fitBoardButton.isSelected());
            boardScroll.revalidate();
        });
        boardButtons.add(fitBoardButton);
        showAllPathsButton.setToolTipText("Show every Snakes & Ladders snake and ladder path.");
        showAllPathsButton.addActionListener(event -> boardPanel.setShowAllPaths(showAllPathsButton.isSelected()));
        boardButtons.add(showAllPathsButton);
        jumpToTaskButton.setToolTipText("Select and reveal your current Snakes & Ladders task or a Bingo task you are working on.");
        jumpToTaskButton.addActionListener(event -> {
            ParentsGuildPlugin.BingoBoardCell cell = boardPanel.currentTask();
            if (cell != null) boardPanel.selectAndReveal(cell);
        });
        boardButtons.add(jumpToTaskButton);
        toolbar.add(leftButtons, BorderLayout.NORTH);
        syncStatus.setToolTipText("Refresh retries website board sync. Update WOM refreshes account progress.");
        toolbar.add(syncStatus, BorderLayout.CENTER);

        final JButton openWebsiteBoardButton = new JButton("Open Website Board");
        openWebsiteBoardButton.setToolTipText("Opens the website board; it does not refresh the in-game board data.");
        openWebsiteBoardButton.addActionListener(event -> plugin.openWebsiteBingoBoard());
        boardButtons.add(openWebsiteBoardButton);
        for (JPanel group : new JPanel[]{syncButtons, boardButtons})
        {
            for (java.awt.Component component : group.getComponents())
            {
                if (component instanceof javax.swing.AbstractButton) ParentsGuildUi.styleButton((javax.swing.AbstractButton) component, component == jumpToTaskButton);
            }
        }
        metricBaselineWarning.setEditable(false);
        metricBaselineWarning.setFocusable(false);
        metricBaselineWarning.setLineWrap(true);
        metricBaselineWarning.setWrapStyleWord(true);
        metricBaselineWarning.setFont(syncStatus.getFont().deriveFont(Font.BOLD));
        metricBaselineWarning.setForeground(new Color(255, 210, 132));
        metricBaselineWarning.setBackground(new Color(48, 32, 15));
        metricBaselineWarning.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(240, 179, 79), 2),
            BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        metricBaselineWarning.setVisible(false);
        watchTextWidth(syncStatus);
        watchTextWidth(metricBaselineWarning);
        toolbar.add(metricBaselineWarning, BorderLayout.SOUTH);
        return toolbar;
    }

    private static void watchTextWidth(javax.swing.JTextArea area)
    {
        area.addComponentListener(new java.awt.event.ComponentAdapter()
        {
            private int measuredWidth;
            @Override public void componentResized(java.awt.event.ComponentEvent event)
            {
                if (area.getWidth() > 0 && measuredWidth != area.getWidth())
                {
                    measuredWidth = area.getWidth();
                    ParentsGuildUi.fitWrappedText(area, measuredWidth);
                    area.revalidate();
                }
            }
        });
    }

    void updateBoardState(ParentsGuildPlugin.BingoBoardState state)
    {
        if (SwingUtilities.isEventDispatchThread())
        {
            setTitle("ParentsGuild " + state.gameLabel() + " Board");
            final String feedback = plugin.uiFeedback();
            syncStatus.setText(ParentsGuildPanel.conditionalBoardSyncGuidance(plugin.boardSyncStatus())
                + (feedback.isEmpty() ? "" : "\n" + feedback));
            syncStatus.setToolTipText(plugin.boardSyncTimestampTooltip());
            updateWomButton.setEnabled(plugin.canUpdateWomFromBoard());
            updateWomButton.setToolTipText(plugin.womUpdateTooltip());
            ParentsGuildUi.fitWrappedText(syncStatus, syncStatus.getWidth() > 0 ? syncStatus.getWidth() : 600);
            final boolean baselineWarningVisible = !state.getMetricBaselineWarning().isEmpty();
            ParentsGuildUi.styleButton(updateWomButton, baselineWarningVisible);
            ParentsGuildUi.styleButton(jumpToTaskButton, !baselineWarningVisible);
            metricBaselineWarning.setText(state.getMetricBaselineWarning());
            metricBaselineWarning.setVisible(baselineWarningVisible);
            if (baselineWarningVisible) ParentsGuildUi.fitWrappedText(metricBaselineWarning,
                metricBaselineWarning.getWidth() > 0 ? metricBaselineWarning.getWidth() : 600);
            refreshingBoard = true;
            try { boardPanel.setBoardState(state); }
            finally { refreshingBoard = false; }
            if (!state.isChutesLadders()) boardPanel.setShowAllPaths(false);
            showAllPathsButton.setVisible(state.isChutesLadders());
            showAllPathsButton.setSelected(boardPanel.isShowingAllPaths());
            showAllPathsButton.getParent().revalidate();
            showAllPathsButton.getParent().repaint();
            jumpToTaskButton.setEnabled(boardPanel.currentTask() != null);
            jumpToTaskButton.setToolTipText(boardPanel.currentTask() != null
                ? "Select your current task and open its details."
                : "No current task. In Bingo, mark a tile as Working on This first.");
            tileDetailsPanel.setPendingProofTasks(state.getPendingProofTasks());
            if (sizedRows == 0 && state.isVisible())
            {
                sizedRows = state.getRowsCount();
                pack();
                final Rectangle screen = getGraphicsConfiguration().getBounds();
                final java.awt.Insets insets = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(getGraphicsConfiguration());
                setSize(Math.min(getWidth(), screen.width - insets.left - insets.right - 32),
                    Math.min(getHeight(), screen.height - insets.top - insets.bottom - 32));
                closedMinimumSize = new Dimension(Math.min(420, getWidth()), Math.min(300, getHeight()));
                setMinimumSize(closedMinimumSize);
            }
            return;
        }

        SwingUtilities.invokeLater(() -> updateBoardState(state));
    }

    private void showTileDetails(ParentsGuildPlugin.BingoBoardCell cell)
    {
        if (cell == null) { closeTileDetails(); return; }
        if (refreshingBoard && !detailsOpen) return;
        if (!detailsOpen)
        {
            detailsOpen = true;
            boardAndDetails.setRightComponent(tileDetailsPanel);
            boardAndDetails.setDividerSize(6);
            detailsLayoutInitialized = false;
            updateDetailsLayout();
            validate();
        }
        tileDetailsPanel.setCell(cell);
    }

    private void closeTileDetails()
    {
        detailsOpen = false;
        detailsLayoutInitialized = false;
        boardAndDetails.setRightComponent(null);
        boardAndDetails.setDividerSize(0);
        boardScroll.setMinimumSize(null);
        if (closedMinimumSize != null) setMinimumSize(closedMinimumSize);
        boardAndDetails.revalidate();
    }

    private void updateDetailsLayout()
    {
        if (!detailsOpen || boardAndDetails.getWidth() <= 0) return;
        final boolean stacked = boardAndDetails.getWidth() < DETAILS_BREAKPOINT;
        if (detailsLayoutInitialized && detailsStacked == stacked) return;
        detailsLayoutInitialized = true;
        detailsStacked = stacked;
        boardAndDetails.setOrientation(stacked ? JSplitPane.VERTICAL_SPLIT : JSplitPane.HORIZONTAL_SPLIT);
        tileDetailsPanel.setCompact(stacked);
        final Dimension original = closedMinimumSize == null ? new Dimension(420, 300) : closedMinimumSize;
        if (stacked)
        {
            final java.awt.Insets screenInsets = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(getGraphicsConfiguration());
            final int screenHeight = getGraphicsConfiguration().getBounds().height - screenInsets.top - screenInsets.bottom - 24;
            final int chromeHeight = getHeight() - boardAndDetails.getHeight();
            final double cols = boardColumns(boardPanel.state);
            final int rows = Math.max(1, boardPanel.state.getRowsCount());
            final int gap = boardPanel.state.isChutesLadders() ? 0 : GRID_GAP;
            final int cellSize = Math.max(48, Math.min(110, (int) ((boardAndDetails.getWidth() - 32 - (cols - 1) * gap) / cols)));
            final int boardHeight = Math.min(HEADER_HEIGHT + PANEL_PADDING * 4 + rows * cellSize + (rows - 1) * gap,
                Math.max(100, screenHeight - chromeHeight - DETAILS_DRAWER_HEIGHT - 6));
            boardScroll.setMinimumSize(new Dimension(0, boardHeight));
            final int minimumHeight = Math.min(screenHeight, boardHeight + DETAILS_DRAWER_HEIGHT + 6 + chromeHeight);
            setMinimumSize(new Dimension(original.width, Math.max(original.height, minimumHeight)));
            if (getHeight() < minimumHeight) setSize(getWidth(), minimumHeight);
            boardAndDetails.setDividerLocation(Math.max(boardHeight, boardAndDetails.getHeight() - DETAILS_DRAWER_HEIGHT - 6));
        }
        else
        {
            boardScroll.setMinimumSize(new Dimension(Math.min(450, boardPanel.state.getColsCount() * 48 + 32), 0));
            setMinimumSize(original);
            boardAndDetails.setDividerLocation(Math.max(200, boardAndDetails.getWidth() - 286));
        }
    }

    private static double boardColumns(ParentsGuildPlugin.BingoBoardState state)
    {
        int turns = state.isChutesLadders() ? Math.max(0, Math.min(2, state.getRowsCount() - 1)) : 0;
        return Math.max(1, state.getColsCount()) + turns * 0.5;
    }

    static int boardCellSize(int width, int height, int rows, double cols, int gap, boolean fit)
    {
        final double availableWidth = Math.max(1, width - PANEL_PADDING * 4 - gap * Math.max(0, cols - 1));
        final int availableHeight = Math.max(1, height - HEADER_HEIGHT - PANEL_PADDING * 4 - gap * Math.max(0, rows - 1));
        return fit ? Math.max(1, (int) Math.min(availableWidth / Math.max(1, cols), availableHeight / Math.max(1, rows))) : MIN_CELL_SIZE;
    }

    static int tileProgressValue(ParentsGuildPlugin.BingoBoardCell cell)
    {
        if (cell == null) return 0;
        if (cell.isCompleted()) return 1000;
        double progress = cell.getApprovedCompletions();
        double target = cell.getRequiredCompletions();
        if ("multi_metric".equals(cell.getTileType()))
        {
            final java.util.regex.Matcher counts = java.util.regex.Pattern.compile("^(\\d+)/(\\d+) metrics$")
                .matcher(cell.getProgressText() == null ? "" : cell.getProgressText());
            if (!counts.matches()) return 0;
            progress = Double.parseDouble(counts.group(1));
            target = Double.parseDouble(counts.group(2));
        }
        else if ("metric".equals(cell.getTileType()))
        {
            progress = cell.getProgressValue();
            target = cell.getTargetValue();
        }
        return target <= 0 ? 0 : (int) Math.round(1000D * Math.max(0D, Math.min(1D, progress / target)));
    }

    private static class BoardPanel extends JPanel implements Scrollable
    {
        private final ParentsGuildPlugin plugin;
        private final Consumer<ParentsGuildPlugin.BingoBoardCell> tileSelectionListener;
        private final List<ProofButtonTarget> proofButtonTargets = new ArrayList<>();
        private final List<TileTarget> tileTargets = new ArrayList<>();
        private final Map<String, ParentsGuildPlugin.TileNote> notes = new HashMap<>();
        private Consumer<ParentsGuildPlugin.BingoBoardCell> openNotes;
        private ParentsGuildPlugin.BingoBoardCell hoveredTile;
        private Rectangle notebook;
        private long noteSession = -1;
        private long nextNoteLoad;
        private boolean loadingNotes;
        private String noteError;
        private Runnable notesReady;
        private final Map<Rectangle, String> pieceTooltips = new HashMap<>();
        private final List<Rectangle> occupiedSquares = new ArrayList<>();
        private Rectangle hoveredSquare;
        private final Map<BufferedImage, BufferedImage> centeredArtwork = new HashMap<>();
        private ParentsGuildPlugin.BingoBoardState state = ParentsGuildPlugin.BingoBoardState.hidden();
        private ParentsGuildPlugin.BingoBoardCell selectedCell;
        private boolean fitToViewport = true;
        private boolean showAllPaths;
        private ParentsGuildPlugin.BoardConnection hoveredConnection;
        private ParentsGuildPlugin.BoardConnection pinnedConnection;

        private long animationEndsAt;
        private final List<RouteEndpointTarget> routeEndpointTargets = new ArrayList<>();
        private final javax.swing.Timer routeAnimationTimer;

        private static final int ROUTE_ANIMATION_MILLIS = 1800;

        void setFitToViewport(boolean fit)
        {
            fitToViewport = fit;
            revalidate();
            repaint();
        }

        void setShowAllPaths(boolean show)
        {
            showAllPaths = show;
            repaint();
        }

        boolean isShowingAllPaths()
        {
            return showAllPaths;
        }

        ParentsGuildPlugin.BingoBoardCell currentTask()
        {
            if (state.isChutesLadders()) return state.currentLanding();
            for (List<ParentsGuildPlugin.BingoBoardCell> row : state.getGrid()) for (ParentsGuildPlugin.BingoBoardCell cell : row)
                if (cell.isWorkingByMe() && !cell.isCompleted()) return cell;
            return null;
        }

        void selectAndReveal(ParentsGuildPlugin.BingoBoardCell cell)
        {
            selectedCell = cell;
            tileSelectionListener.accept(cell);
            for (TileTarget target : tileTargets)
                if (target.cell.getTileId().equals(cell.getTileId())) { scrollRectToVisible(target.bounds); break; }
            repaint();
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 24; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) { return Math.max(24, (orientation == SwingConstants.VERTICAL ? visible.height : visible.width) - 24); }
        @Override public boolean getScrollableTracksViewportWidth() { return fitToViewport; }
        @Override public boolean getScrollableTracksViewportHeight() { return fitToViewport; }

        BoardPanel(ParentsGuildPlugin plugin, Consumer<ParentsGuildPlugin.BingoBoardCell> tileSelectionListener)
        {
            this.plugin = plugin;
            this.tileSelectionListener = tileSelectionListener;
            routeAnimationTimer = new javax.swing.Timer(70, event -> {
                if (System.currentTimeMillis() >= animationEndsAt)
                {
                    animationEndsAt = 0;
                    ((javax.swing.Timer) event.getSource()).stop();
                }
                repaint();
            });
            routeAnimationTimer.setRepeats(true);
            routeAnimationTimer.setInitialDelay(0);
            setBackground(BACKGROUND);
            setBorder(BorderFactory.createEmptyBorder(PANEL_PADDING, PANEL_PADDING, PANEL_PADDING, PANEL_PADDING));
            setToolTipText("Take and submit screenshot");
            final MouseAdapter mouseAdapter = new MouseAdapter()
            {
                @Override
                public void mouseClicked(MouseEvent event)
                {
                    if (notebook != null && notebook.contains(event.getPoint()) && hoveredTile != null)
                    {
                        selectedCell = hoveredTile;
                        openNotes.accept(selectedCell);
                        repaint();
                        return;
                    }
                    final ParentsGuildPlugin.BingoBoardCell cell = cellForProofButton(event.getX(), event.getY());
                    if (cell != null)
                    {
                        plugin.submitBingoTileProof(cell);
                        return;
                    }

                    final ParentsGuildPlugin.BingoBoardCell selected = cellForTile(event.getX(), event.getY());
                    final ParentsGuildPlugin.BoardConnection route = routeAtPoint(event.getX(), event.getY());
                    pinnedConnection = pinnedConnection == route ? null : route;
                    repaint();
                    if (selected != null && (route == null || route.getTo() == selected.getSquareNumber()))
                    {
                        selectedCell = selected;
                        tileSelectionListener.accept(selected);
                        repaint();
                    }
                }

                @Override
                public void mouseMoved(MouseEvent event)
                {
                    Rectangle occupied = null;
                    for (Rectangle square : occupiedSquares)
                    {
                        if (square.contains(event.getX(), event.getY()))
                        {
                            occupied = square;
                            break;
                        }
                    }
                    if (!java.util.Objects.equals(occupied, hoveredSquare))
                    {
                        hoveredSquare = occupied;
                        repaint();
                    }
                    ParentsGuildPlugin.BingoBoardCell tile = cellForTile(event.getX(), event.getY());
                    if (tile != hoveredTile)
                    {
                        hoveredTile = tile;
                        notebook = null;
                        if (canNote(tile)) refreshNotes();
                        repaint();
                    }
                    ParentsGuildPlugin.BoardConnection nextHovered = routeAtPoint(event.getX(), event.getY());
                    if (nextHovered != hoveredConnection)
                    {
                        hoveredConnection = nextHovered;
                        repaint();
                    }
                    setCursor(cellForProofButton(event.getX(), event.getY()) == null
                        && hoveredConnection == null && (notebook == null || !notebook.contains(event.getPoint())) ? Cursor.getDefaultCursor()
                        : Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                }

                @Override
                public void mouseExited(MouseEvent event)
                {
                    hoveredSquare = null;
                    hoveredTile = null;
                    notebook = null;
                    hoveredConnection = null;
                    setCursor(Cursor.getDefaultCursor());
                    repaint();
                }
            };
            addMouseListener(mouseAdapter);
            addMouseMotionListener(mouseAdapter);
        }

        private static boolean canNote(ParentsGuildPlugin.BingoBoardCell tile)
        {
            return tile != null && tile.isRevealed() && !tile.isCompleted()
                && !java.util.Arrays.asList("blank", "origin_pathway", "wildcard").contains(tile.getTileType());
        }

        private void refreshNotes()
        {
            long session = plugin.noteSession();
            if (session < 0 || loadingNotes || (noteSession == session && System.currentTimeMillis() < nextNoteLoad)) return;
            noteSession = session;
            loadingNotes = true;
            noteError = null;
            plugin.loadTileNotes(result -> finishNotes(session, result, null),
                error -> finishNotes(session, java.util.Collections.emptyMap(), error));
        }

        private void finishNotes(long session, Map<String, ParentsGuildPlugin.TileNote> result, String error)
        {
            loadingNotes = false;
            notes.clear();
            if (plugin.noteSession() == session)
            {
                notes.putAll(result);
                noteError = error;
                nextNoteLoad = System.currentTimeMillis() + (error == null ? 30000 : 5000);
            }
            Runnable ready = notesReady;
            notesReady = null;
            if (ready != null) ready.run();
            repaint();
        }

        void setBoardState(ParentsGuildPlugin.BingoBoardState nextState)
        {
            final boolean sameTeam = nextState != null && java.util.Objects.equals(state.getBingoName(), nextState.getBingoName())
                && java.util.Objects.equals(state.getTeamName(), nextState.getTeamName());
            final ParentsGuildPlugin.ChutesLaddersState oldRace = sameTeam ? state.getRace() : null;
            final ParentsGuildPlugin.ChutesLaddersState nextRace = nextState == null ? null : nextState.getRace();
            final ParentsGuildPlugin.BoardConnection oldPinned = sameTeam ? pinnedConnection : null;
            centeredArtwork.clear();
            state = nextState == null ? ParentsGuildPlugin.BingoBoardState.hidden() : nextState;
            hoveredConnection = null;
            hoveredTile = sameTeam && hoveredTile != null ? matchingTile(hoveredTile.getTileId()) : null;
            notebook = null;
            if (!sameTeam || noteSession != plugin.noteSession())
            {
                notes.clear();
                nextNoteLoad = 0;
            }
            pinnedConnection = findConnection(nextRace, oldPinned);
            animateObservedMove(oldRace, nextRace);
            if (selectedCell != null)
            {
                selectedCell = matchingTile(selectedCell.getTileId());
                tileSelectionListener.accept(selectedCell);
            }
            revalidate();
            repaint();
        }

        private void animateObservedMove(ParentsGuildPlugin.ChutesLaddersState oldRace,
            ParentsGuildPlugin.ChutesLaddersState nextRace)
        {
            if (oldRace == null || nextRace == null)
            {
                routeAnimationTimer.stop();
                animationEndsAt = 0;
                return;
            }
            if (oldRace.getPosition() != nextRace.getPosition() && !nextRace.getLastTransitions().isEmpty())
            {
                animationEndsAt = System.currentTimeMillis() + ROUTE_ANIMATION_MILLIS;
                routeAnimationTimer.restart();
            }
        }

        private static ParentsGuildPlugin.BoardConnection findConnection(
            ParentsGuildPlugin.ChutesLaddersState race, ParentsGuildPlugin.BoardConnection wanted)
        {
            if (race == null || wanted == null) return null;
            for (ParentsGuildPlugin.BoardConnection connection : race.getConnections())
            {
                if (connection.getFrom() == wanted.getFrom() && connection.getTo() == wanted.getTo()) return connection;
            }
            return null;
        }

        private ParentsGuildPlugin.BingoBoardCell matchingTile(String tileId)
        {
            if (tileId == null || tileId.trim().isEmpty())
            {
                return null;
            }
            for (List<ParentsGuildPlugin.BingoBoardCell> row : state.getGrid())
            {
                for (ParentsGuildPlugin.BingoBoardCell cell : row)
                {
                    if (tileId.equals(cell.getTileId()))
                    {
                        return cell;
                    }
                }
            }
            return null;
        }

        @Override
        public String getToolTipText(MouseEvent event)
        {
            if (notebook != null && notebook.contains(event.getPoint()) && hoveredTile != null)
            {
                if (plugin.noteSession() < 0 || plugin.noteSession() != noteSession) return "Connect Discord to use team notes";
                ParentsGuildPlugin.TileNote note = notes.get(hoveredTile.getTileId());
                return note != null ? note.tooltip() : loadingNotes ? "Loading team notes..." : "Team notes unavailable";
            }
            if (cellForProofButton(event.getX(), event.getY()) != null)
            {
                return "Take and submit screenshot";
            }
            for (Map.Entry<Rectangle, String> piece : pieceTooltips.entrySet())
            {
                if (piece.getKey().contains(event.getPoint())) return piece.getValue();
            }

            final ParentsGuildPlugin.BingoBoardCell cell = cellForTile(event.getX(), event.getY());
            return cell == null ? null : cell.getTooltipText();
        }

        @Override
        public Dimension getPreferredSize()
        {
            final int cols = Math.max(1, state.getColsCount());
            final int rows = Math.max(1, state.getRowsCount());
            final int gap = state.isChutesLadders() ? 0 : GRID_GAP;
            return new Dimension(
                (int) (MIN_CELL_SIZE * boardColumns(state)) + (gap * (cols - 1)) + (PANEL_PADDING * 4),
                HEADER_HEIGHT + (MIN_CELL_SIZE * rows) + (gap * (rows - 1)) + (PANEL_PADDING * 4)
            );
        }

        @Override
        protected void paintComponent(Graphics graphics)
        {
            super.paintComponent(graphics);
            final Graphics2D graphics2D = (Graphics2D) graphics.create();
            try
            {
                renderBoard(graphics2D);
            }
            finally
            {
                graphics2D.dispose();
            }
        }

        private void renderBoard(Graphics2D graphics)
        {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            final int width = getWidth() - (PANEL_PADDING * 2);
            final int height = getHeight() - (PANEL_PADDING * 2);
            final int x = PANEL_PADDING;
            final int y = PANEL_PADDING;

            graphics.setColor(BACKGROUND);
            graphics.fillRect(0, 0, getWidth(), getHeight());
            graphics.setColor(PANEL_BORDER);
            graphics.drawRect(x, y, Math.max(1, width), Math.max(1, height));
            proofButtonTargets.clear();
            tileTargets.clear();
            pieceTooltips.clear();
            occupiedSquares.clear();
            routeEndpointTargets.clear();

            if (state == null || !state.isVisible())
            {
                graphics.setColor(HEADER_COLOR);
                graphics.setFont(graphics.getFont().deriveFont(Font.BOLD, 16F));
                graphics.drawString("No active bingo board loaded.", x + 14, y + 30);
                return;
            }

            final int cols = Math.max(1, state.getColsCount());
            final int rows = Math.max(1, state.getRowsCount());
            final int gap = state.isChutesLadders() ? 0 : GRID_GAP;
            final int cellSize = boardCellSize(getWidth(), getHeight(), rows, boardColumns(state), gap, fitToViewport);

            final Font originalFont = graphics.getFont();
            final Font titleFont = originalFont.deriveFont(Font.BOLD, 20F);
            final Font teamFont = originalFont.deriveFont(Font.PLAIN, 15F);
            final Font cellFont = originalFont.deriveFont(Font.BOLD, 15F);
            final Font progressFont = originalFont.deriveFont(Font.BOLD, 13F);

            graphics.setFont(titleFont);
            graphics.setColor(HEADER_COLOR);
            graphics.drawString(trimToWidth(graphics.getFontMetrics(), state.getBingoName(), width - 28), x + 14, y + 24);
            graphics.setFont(teamFont);
            graphics.setColor(TEAM_COLOR);
            graphics.drawString(trimToWidth(graphics.getFontMetrics(), state.getTeamName() + (state.isChutesLadders()
                ? "  |  " + state.getRace().displayStatus() + "  |  "
                    + (state.getRace().getPosition() > 0 ? "Square " + state.getRace().getPosition() : "Start")
                : ""), width - 28), x + 14, y + 44);

            final String membersText = String.join(", ", state.getTeamMembers());
            if (!membersText.isEmpty())
            {
                final Font membersFont = originalFont.deriveFont(Font.PLAIN, 13F);
                graphics.setFont(membersFont);
                final FontMetrics membersMetrics = graphics.getFontMetrics();
                final List<String> memberLines = wrapLines(membersMetrics, "Members: " + membersText, width - 28, 2);
                graphics.setColor(new Color(190, 184, 168));
                int membersY = y + 64;
                for (String line : memberLines)
                {
                    graphics.drawString(line, x + 14, membersY);
                    membersY += membersMetrics.getHeight();
                }
            }

            final List<List<ParentsGuildPlugin.BingoBoardCell>> grid = state.getGrid();
            if (state.isChutesLadders())
            {
                final int boardX = (int) ((getWidth() - boardColumns(state) * cellSize) / 2) + (rows > 2 ? cellSize / 2 : 0);
                renderRace(graphics, boardX, y + HEADER_HEIGHT, rows, cols, cellSize, cellFont, progressFont);
                return;
            }
            for (int rowIndex = 0; rowIndex < Math.min(rows, grid.size()); rowIndex++)
            {
                final List<ParentsGuildPlugin.BingoBoardCell> row = grid.get(rowIndex);
                for (int colIndex = 0; colIndex < Math.min(cols, row.size()); colIndex++)
                {
                    final ParentsGuildPlugin.BingoBoardCell cell = row.get(colIndex);
                    final int cellX = x + PANEL_PADDING + (colIndex * (cellSize + GRID_GAP));
                    final int cellY = y + HEADER_HEIGHT + (rowIndex * (cellSize + GRID_GAP));
                    tileTargets.add(new TileTarget(new Rectangle(cellX, cellY, cellSize, cellSize), cell));
                    final Rectangle proofButton = drawCell(
                        graphics, cell, cellX, cellY, cellSize, cellSize, cellFont, progressFont, cell == selectedCell
                    );
                    if (proofButton != null)
                    {
                        proofButtonTargets.add(new ProofButtonTarget(proofButton, cell));
                    }
                }
            }

            graphics.setFont(originalFont);
        }

        private static void drawRowTurn(Graphics2D graphics, int edge, int top, int size, boolean right)
        {
            final Graphics2D turn = (Graphics2D) graphics.create();
            try
            {
                turn.translate(edge, top);
                turn.scale((right ? size : -size) / 48.0, size / 48.0);
                turn.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                final java.awt.geom.Rectangle2D tile = new java.awt.geom.Rectangle2D.Double(0.5, 0.5, 23, 95);
                turn.setPaint(new GradientPaint(0, 0, CELL_DEFAULT, 0, 96, CELL_BOTTOM));
                turn.fill(tile);
                turn.setColor(CELL_BORDER);
                turn.setStroke(new BasicStroke(1F));
                turn.draw(tile);
                final java.awt.geom.Path2D arrow = new java.awt.geom.Path2D.Double();
                arrow.moveTo(4, 72);
                arrow.lineTo(10, 72);
                arrow.quadTo(17, 72, 17, 65);
                arrow.lineTo(17, 31);
                arrow.quadTo(17, 24, 10, 24);
                arrow.lineTo(9, 24);
                turn.setColor(new Color(0xf3cc75));
                turn.setStroke(new BasicStroke(1.6F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                turn.draw(arrow);
                turn.fillPolygon(new int[]{2, 10, 10}, new int[]{24, 20, 28}, 3);
            }
            finally { turn.dispose(); }
        }

        private void renderRace(Graphics2D graphics, int x, int y, int rows, int cols, int size, Font cellFont, Font progressFont)
        {
            for (int band = 1; band < rows; band++)
            {
                final boolean right = band % 2 == 1;
                drawRowTurn(graphics, right ? x + cols * size : x, y + (rows - band - 1) * size, size, right);
            }
            final ParentsGuildPlugin.ChutesLaddersState race = state.getRace();
            final Map<Integer, ParentsGuildPlugin.BingoBoardCell> cells = new HashMap<>();
            for (List<ParentsGuildPlugin.BingoBoardCell> row : state.getGrid())
            {
                for (ParentsGuildPlugin.BingoBoardCell cell : row)
                {
                    cells.put(cell.getSquareNumber(), cell);
                }
            }
            final Map<Integer, Rectangle> squares = new HashMap<>();
            for (int number = 1; number <= rows * cols; number++)
            {
                final int rowFromBottom = (number - 1) / cols;
                final int offset = (number - 1) % cols;
                final int col = rowFromBottom % 2 == 0 ? offset : cols - 1 - offset;
                final int cellX = x + col * size;
                final int cellY = y + (rows - 1 - rowFromBottom) * size;
                final Rectangle bounds = new Rectangle(cellX, cellY, size, size);
                squares.put(number, bounds);
                ParentsGuildPlugin.BoardConnection origin = null;
                for (ParentsGuildPlugin.BoardConnection connection : race.getConnections())
                {
                    if (connection.getFrom() == number) origin = connection;
                    if (connection.getFrom() == number || connection.getTo() == number)
                    {
                        routeEndpointTargets.add(new RouteEndpointTarget(bounds, connection));
                    }
                }
                final ParentsGuildPlugin.BingoBoardCell cell = cells.get(number);
                if (origin == null && cell != null && cell.isRevealed() && !cell.getTileId().isEmpty())
                {
                    tileTargets.add(new TileTarget(bounds, cell));
                    final Rectangle proof = drawCell(graphics, cell, cellX, cellY, size, size,
                        cellFont, progressFont, cell == selectedCell);
                    if (proof != null)
                    {
                        proofButtonTargets.add(new ProofButtonTarget(proof, cell));
                    }
                }
                else
                {
                    graphics.setPaint(new GradientPaint(cellX, cellY, CELL_DEFAULT, cellX, cellY + size, CELL_BOTTOM));
                    graphics.fill(bounds);
                    graphics.setColor(CELL_BORDER);
                    graphics.draw(bounds);
                    if (origin != null) drawRouteOrigin(graphics, bounds, origin.getTo(), origin.getTo() > number);
                }
            }
            graphics.setFont(progressFont);
            for (Map.Entry<Integer, Rectangle> square : squares.entrySet())
            {
                final Rectangle bounds = square.getValue();
                final String number = Integer.toString(square.getKey());
                drawTextShadow(graphics, number, bounds.x + 5,
                    bounds.y + 2 + graphics.getFontMetrics().getAscent(), new Color(255, 225, 154));
            }
            final Map<Integer, List<ParentsGuildPlugin.BoardPiece>> pieces = new HashMap<>();
            for (ParentsGuildPlugin.BoardPiece piece : race.getPieces())
            {
                pieces.computeIfAbsent(Math.max(1, piece.getPosition()), key -> new ArrayList<>()).add(piece);
            }
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            for (Map.Entry<Integer, List<ParentsGuildPlugin.BoardPiece>> group : pieces.entrySet())
            {
                final Rectangle bounds = squares.get(group.getKey());
                if (bounds == null)
                {
                    continue;
                }
                occupiedSquares.add(bounds);
                final java.awt.Composite previous = graphics.getComposite();
                if (bounds.equals(hoveredSquare))
                {
                    graphics.setComposite(java.awt.AlphaComposite.SrcOver.derive(0.2F));
                }
                final int availableHeight = Math.max(1, size - 24);
                final int pieceSize = Math.min(MAX_PIECE_DISPLAY_SIZE,
                    Math.max(1, (availableHeight - 2 * (group.getValue().size() - 1)) / group.getValue().size()));
                for (int i = 0; i < group.getValue().size(); i++)
                {
                    final ParentsGuildPlugin.BoardPiece piece = group.getValue().get(i);
                    final int pieceX = bounds.x + 2;
                    final int pieceY = bounds.y + size - 2 - (group.getValue().size() - i) * (pieceSize + 2) + 2;
                    pieceTooltips.put(new Rectangle(pieceX, pieceY, pieceSize, pieceSize), piece.getTeamName());
                    final BufferedImage image = piece.getImage();
                    if (image != null && image.getWidth() == image.getHeight()
                        && (image.getWidth() == PIECE_IMAGE_SIZE || image.getWidth() == MAX_PIECE_DISPLAY_SIZE))
                    {
                        graphics.drawImage(image, pieceX, pieceY, pieceSize, pieceSize, null);
                    }
                    else
                    {
                        final String number = Integer.toString(race.getPieces().indexOf(piece) + 1);
                        graphics.setColor(new Color(241, 202, 118));
                        graphics.fillOval(pieceX, pieceY, pieceSize, pieceSize);
                        if (pieceSize >= 14)
                        {
                            final FontMetrics metrics = graphics.getFontMetrics();
                            graphics.setColor(BUTTON_TEXT);
                            graphics.drawString(number, pieceX + (pieceSize - metrics.stringWidth(number)) / 2,
                                pieceY + (pieceSize - metrics.getHeight()) / 2 + metrics.getAscent());
                        }
                    }
                }
                graphics.setComposite(previous);
            }
            final long remaining = animationEndsAt - System.currentTimeMillis();
            for (ParentsGuildPlugin.BoardConnection connection : race.getConnections())
            {
                final Rectangle from = squares.get(connection.getFrom());
                final Rectangle to = squares.get(connection.getTo());
                if (from != null && to != null && !from.equals(to))
                {
                    final boolean moving = remaining > 0 && race.getLastTransitions().contains(connection);
                    final boolean selected = connection == hoveredConnection || connection == pinnedConnection;
                    if (showAllPaths || selected || moving)
                    {
                        drawRoute(graphics, from, to, connection.getTo() > connection.getFrom());
                        highlightRouteEndpoints(graphics, from, to, selected || moving && remaining % 600 > 300);
                    }
                }
            }
            final Rectangle current = squares.get(race.getPosition());
            if (current != null)
            {
                graphics.setStroke(new BasicStroke(1F));
                graphics.setColor(new Color(96, 61, 8));
                graphics.drawRect(current.x + 3, current.y + 3, size - 7, size - 7);
                graphics.setStroke(new BasicStroke(3F));
                graphics.setColor(new Color(255, 207, 69));
                graphics.drawRect(current.x + 1, current.y + 1, size - 3, size - 3);
            }
        }

        private ParentsGuildPlugin.BoardConnection routeAtPoint(int x, int y)
        {
            for (RouteEndpointTarget target : routeEndpointTargets)
            {
                if (target.bounds.contains(x, y)) return target.connection;
            }
            return null;
        }

        private static void highlightRouteEndpoints(Graphics2D graphics, Rectangle from, Rectangle to, boolean strong)
        {
            graphics.setColor(new Color(255, 239, 151, strong ? 175 : 105));
            graphics.setStroke(new BasicStroke(strong ? 3F : 2F));
            graphics.drawRect(from.x + 3, from.y + 3, from.width - 6, from.height - 6);
            graphics.drawRect(to.x + 3, to.y + 3, to.width - 6, to.height - 6);
        }

        private static void drawRouteOrigin(Graphics2D graphics, Rectangle origin, int destination, boolean ladder)
        {
            final Graphics2D icon = (Graphics2D) graphics.create();
            try
            {
                final int size = Math.max(12, origin.width / 2);
                icon.translate(origin.getCenterX(), origin.getCenterY());
                icon.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                icon.setColor(ladder ? new Color(158, 226, 128) : new Color(255, 174, 118));
                icon.setFont(graphics.getFont().deriveFont(Font.BOLD, Math.max(10F, size * .3F)));
                final String label = Integer.toString(destination);
                final FontMetrics metrics = icon.getFontMetrics();
                final int baseline = size / 2 + metrics.getAscent();
                final int arrow = Math.max(7, metrics.getAscent() - 1);
                final int left = -(metrics.stringWidth(label) + arrow + 2) / 2;
                final int center = left + arrow / 2;
                final int tip = ladder ? baseline - arrow : baseline;
                final int wing = tip + (ladder ? 1 : -1) * arrow / 3;
                icon.setStroke(new BasicStroke(Math.max(1.4F, arrow / 7F), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                icon.drawLine(center, baseline - arrow, center, baseline);
                icon.drawLine(center, tip, center - arrow / 3, wing);
                icon.drawLine(center, tip, center + arrow / 3, wing);
                drawTextShadow(icon, label, left + arrow + 2, baseline, icon.getColor());
                icon.scale(size / 32.0, size / 32.0);
                icon.setStroke(new BasicStroke(ladder ? 2.5F : 4F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                if (ladder)
                {
                    icon.rotate(Math.toRadians(23));
                    icon.drawLine(-7, -14, -7, 14);
                    icon.drawLine(7, -14, 7, 14);
                    for (int y = -10; y <= 10; y += 5) icon.drawLine(-7, y, 7, y);
                }
                else
                {
                    final java.awt.geom.Path2D snake = new java.awt.geom.Path2D.Double();
                    snake.moveTo(-11, -12);
                    snake.curveTo(8, -15, 14, -6, -2, -3);
                    snake.curveTo(-18, 0, -12, 6, 2, 7);
                    icon.draw(snake);
                    icon.fillOval(0, 2, 12, 10);
                    icon.setColor(CELL_DEFAULT);
                    icon.fillOval(6, 4, 3, 3);
                }
            }
            finally { icon.dispose(); }
        }

        private static void drawRoute(Graphics2D graphics, Rectangle from, Rectangle to, boolean ladder)
        {
            final Graphics2D routeGraphics = (Graphics2D) graphics.create();
            try
            {
                final double x1 = from.getCenterX();
                final double y1 = from.getCenterY();
                final double dx = x1 - to.getCenterX();
                final double dy = y1 - to.getCenterY();
                final double offset = .24 * from.width / Math.max(Math.abs(dx), Math.abs(dy));
                final double x2 = to.getCenterX() + dx * offset;
                final double y2 = to.getCenterY() + dy * offset;
                final double cx = (x1 + x2) / 2 + .25 * from.width;
                final double cy = (y1 + y2) / 2;
                routeGraphics.setColor(ladder ? new Color(158, 226, 128, 204) : new Color(255, 174, 118, 204));
                routeGraphics.setStroke(ladder
                    ? new BasicStroke(3F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                    : new BasicStroke(3F, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10F, new float[]{4F, 3F}, 0F));
                routeGraphics.draw(new QuadCurve2D.Double(x1, y1, cx, cy, x2, y2));
                routeGraphics.setStroke(new BasicStroke(3F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                drawChevron(routeGraphics, x1, y1, Math.atan2(cy - y1, cx - x1), from.width);
                drawChevron(routeGraphics, x2, y2, Math.atan2(y2 - cy, x2 - cx), from.width);
            }
            finally
            {
                routeGraphics.dispose();
            }
        }

        private static void drawChevron(Graphics2D graphics, double x, double y, double angle, int size)
        {
            final Path2D arrow = new Path2D.Double();
            final double back = size * .08;
            final double side = size * .06;
            arrow.moveTo(x - back * Math.cos(angle) + side * Math.sin(angle),
                y - back * Math.sin(angle) - side * Math.cos(angle));
            arrow.lineTo(x, y);
            arrow.lineTo(x - back * Math.cos(angle) - side * Math.sin(angle),
                y - back * Math.sin(angle) + side * Math.cos(angle));
            graphics.draw(arrow);
        }

        private ParentsGuildPlugin.BingoBoardCell cellForProofButton(int x, int y)
        {
            for (ProofButtonTarget target : proofButtonTargets)
            {
                if (target.bounds.contains(x, y))
                {
                    return target.cell;
                }
            }
            return null;
        }

        private ParentsGuildPlugin.BingoBoardCell cellForTile(int x, int y)
        {
            for (TileTarget target : tileTargets)
            {
                if (target.bounds.contains(x, y))
                {
                    return target.cell;
                }
            }
            return null;
        }

        private Rectangle drawCell(Graphics2D graphics, ParentsGuildPlugin.BingoBoardCell cell, int x, int y, int width, int height, Font cellFont, Font progressFont, boolean selected)
        {
            final Graphics2D clipped = (Graphics2D) graphics.create();
            try
            {
                clipped.clipRect(x, y, width, height);
                return drawCellContent(clipped, cell, x, y, width, height, cellFont, progressFont, selected);
            }
            finally { clipped.dispose(); }
        }

        private Rectangle drawCellContent(Graphics2D graphics, ParentsGuildPlugin.BingoBoardCell cell, int x, int y, int width, int height, Font cellFont, Font progressFont, boolean selected)
        {
            final boolean race = cell.isChutesLadders();
            final boolean pathway = "origin_pathway".equals(cell.getTileType());
            final Color fill = !race && cell.isCompleted()
                ? new Color(43, 52, 29)
                : (cell.isPending() ? new Color(53, 44, 24) : CELL_DEFAULT);
            final BufferedImage backgroundImage = cell.getBackgroundImage();
            graphics.setPaint(new GradientPaint(x, y, fill, x, y + height, CELL_BOTTOM));
            graphics.fillRect(x, y, width, height);
            graphics.setColor(CELL_BORDER);
            graphics.drawRect(x, y, width, height);
            if (!cell.isCompleted() && !cell.getWorkerNames().isEmpty())
            {
                graphics.setColor(TICK_COMPLETE);
                graphics.fillOval(x + width - 12, y + 5, 7, 7);
            }
            if (selected)
            {
                graphics.setColor(PANEL_BORDER);
                graphics.drawRect(x + 1, y + 1, Math.max(1, width - 2), Math.max(1, height - 2));
            }

            final boolean tiny = Math.min(width, height) < 70;
            graphics.setFont(cellFont.deriveFont(Math.max(tiny ? 8F : 11F, Math.min(18F, width * .105F))));
            final FontMetrics metrics = graphics.getFontMetrics();
            final String progressText = race ? "" : safeProgress(cell.getProgressText());
            final boolean compact = height < 110;
            final int maxLabelLines = tiny ? 1 : compact ? 2 : 3;
            final List<String> lines = wrapLines(metrics, pathway ? "" : safeLabel(cell.getLabel()), width - 14, maxLabelLines);
            graphics.setColor(TEXT_COLOR);
            int textY = y + (race
                ? 1 + graphics.getFontMetrics(progressFont).getAscent() + metrics.getAscent()
                : tiny ? 12 : compact ? 14 : 32);
            if (!race && !compact)
            {
                graphics.setFont(progressFont.deriveFont(Math.max(9F, Math.min(13F, width * .08F))));
                final String type = safeProgress(cell.getTileType()).replace('_', ' ').toUpperCase(java.util.Locale.ROOT);
                final FontMetrics typeMetrics = graphics.getFontMetrics();
                final String typeLabel = trimToWidth(typeMetrics, type, width - 12);
                drawTextShadow(graphics, typeLabel, x + (width - typeMetrics.stringWidth(typeLabel)) / 2, y + 14, PANEL_BORDER);
                graphics.setFont(metrics.getFont());
            }
            for (String line : lines)
            {
                graphics.setColor(new Color(0, 0, 0, 150));
                final int textX = x + Math.max(5, (width - metrics.stringWidth(line)) / 2);
                graphics.drawString(line, textX + 1, textY + 1);
                graphics.setColor(HEADER_COLOR);
                graphics.drawString(line, textX, textY);
                textY += metrics.getHeight() - 2;
            }

            final boolean eligible = proofButtonEligible(cell);
            final int reservedBottom = race ? 6 : compact ? 15 : 21;
            final int titleBottom = lines.isEmpty() ? y + 18 : textY - metrics.getHeight() + metrics.getDescent() + 4;
            final int imageTop = compact ? titleBottom : Math.max(y + 28, textY + 2);
            final int imageBottom = y + height - reservedBottom;
            if (backgroundImage != null && imageBottom > imageTop)
            {
                final BufferedImage artwork = centeredArtwork.computeIfAbsent(backgroundImage, ParentsGuildPlugin::cropTransparentBorder);
                drawCellItemImage(graphics, artwork, x + width / 10, imageTop, width - width / 5, imageBottom - imageTop, .9D);
            }

            if (!race && cell.isCompleted())
            {
                graphics.setColor(new Color(0, 0, 0, 105));
                graphics.fillRect(x + 2, y + 2, width - 3, height - 3);
            }

            if (!race && !pathway && !"blank".equals(cell.getTileType()))
            {
                graphics.setFont(compact ? progressFont.deriveFont(Math.max(8F, Math.min(11F, width * .11F))) : progressFont);
                final FontMetrics progressMetrics = graphics.getFontMetrics();
                final String trimmedProgress = trimToWidth(progressMetrics, progressText, width - (compact ? 8 : 42));
                if (!trimmedProgress.isEmpty())
                {
                    drawProgressText(graphics, progressMetrics, trimmedProgress,
                        x + (width - progressMetrics.stringWidth(trimmedProgress)) / 2, y + height - 5);
                }
            }

            if (cell == hoveredTile && canNote(cell))
            {
                notebook = new Rectangle(x + width - 25, y + height - (eligible ? 49 : 25), 24, 24);
                ParentsGuildPlugin.TileNote note = notes.get(cell.getTileId());
                boolean filled = note != null && (!note.getStrategy().isEmpty() || !note.getHelp().isEmpty());
                graphics.setColor(new Color(255, 211, 109, filled ? 255 : 120));
                graphics.setStroke(new BasicStroke(1.6F));
                graphics.drawRoundRect(notebook.x + 5, notebook.y + 3, 14, 17, 3, 3);
                for (int i = 7; i <= 15; i += 4)
                {
                    graphics.drawLine(notebook.x + 3, notebook.y + i, notebook.x + 7, notebook.y + i);
                    graphics.drawLine(notebook.x + 10, notebook.y + i, notebook.x + 16, notebook.y + i);
                }
            }
            if (!eligible)
            {
                return null;
            }

            final Rectangle proofButton = new Rectangle(x + width - 25, y + height - 25, 24, 24);
            drawScreenshotButton(graphics, proofButton);
            return proofButton.intersection(new Rectangle(x, y, width, height));
        }

        private static void drawProgressText(Graphics2D graphics, FontMetrics metrics, String progressText, int x, int y)
        {
            final int pendingStart = progressText.indexOf("(+");
            final int pendingEnd = progressText.indexOf(")/", pendingStart + 2);
            if (pendingStart < 0 || pendingEnd < 0)
            {
                drawTextShadow(graphics, progressText, x, y, new Color(236, 222, 174));
                return;
            }

            final String approvedText = progressText.substring(0, pendingStart);
            final String openText = "(+";
            final String pendingText = progressText.substring(pendingStart + 2, pendingEnd);
            final String closeText = progressText.substring(pendingEnd);
            int drawX = x;
            drawTextShadow(graphics, approvedText, drawX, y, TICK_COMPLETE);
            drawX += metrics.stringWidth(approvedText);
            drawTextShadow(graphics, openText, drawX, y, new Color(236, 222, 174));
            drawX += metrics.stringWidth(openText);
            drawTextShadow(graphics, pendingText, drawX, y, TICK_PENDING);
            drawX += metrics.stringWidth(pendingText);
            drawTextShadow(graphics, closeText, drawX, y, new Color(236, 222, 174));
        }

        private static void drawTextShadow(Graphics2D graphics, String text, int x, int y, Color color)
        {
            if (text == null || text.isEmpty())
            {
                return;
            }
            graphics.setColor(new Color(0, 0, 0, 150));
            graphics.drawString(text, x + 1, y + 1);
            graphics.setColor(color);
            graphics.drawString(text, x, y);
        }

        private static void drawScreenshotButton(Graphics2D graphics, Rectangle bounds)
        {
            final Graphics2D buttonGraphics = (Graphics2D) graphics.create();
            try
            {
                buttonGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                buttonGraphics.setColor(new Color(255, 211, 109));
                buttonGraphics.setStroke(new java.awt.BasicStroke(2F, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                buttonGraphics.drawRect(bounds.x + 5, bounds.y + 8, 14, 10);
                buttonGraphics.drawLine(bounds.x + 8, bounds.y + 8, bounds.x + 10, bounds.y + 5);
                buttonGraphics.drawLine(bounds.x + 10, bounds.y + 5, bounds.x + 14, bounds.y + 5);
                buttonGraphics.drawLine(bounds.x + 14, bounds.y + 5, bounds.x + 16, bounds.y + 8);
                buttonGraphics.drawOval(bounds.x + 10, bounds.y + 10, 4, 4);
            }
            finally
            {
                buttonGraphics.dispose();
            }
        }


        private static void drawCellItemImage(Graphics2D graphics, BufferedImage image, int x, int y, int width, int height, double imageFill)
        {
            final double scale = Math.min(width / (double) image.getWidth(), height / (double) image.getHeight()) * imageFill;
            final int drawWidth = Math.max(1, (int) Math.ceil(image.getWidth() * scale));
            final int drawHeight = Math.max(1, (int) Math.ceil(image.getHeight() * scale));
            final int drawX = x + ((width - drawWidth) / 2);
            final int drawY = y + ((height - drawHeight) / 2);
            graphics.drawImage(image, drawX, drawY, drawWidth, drawHeight, null);
        }

        private boolean proofButtonEligible(ParentsGuildPlugin.BingoBoardCell cell)
        {
            final String tileType = safeProgress(cell == null ? "" : cell.getTileType()).toLowerCase();
            return cell != null
                && (cell.isActionable() || state.allowsAdditionalProof(cell))
                && cell.getTileId() != null
                && !cell.getTileId().trim().isEmpty()
                && ("manual".equals(tileType)
                    || "drop".equals(tileType)
                    || "multi_item".equals(tileType)
                    || ("multi_metric".equals(tileType) && cell.isScreenshotProofEnabled()))
                && !cell.isCompleted();
        }

        private static String safeLabel(String label)
        {
            final String cleaned = label == null ? "" : label.trim();
            return cleaned.isEmpty() ? "Blank" : cleaned;
        }

        private static String safeProgress(String progress)
        {
            return progress == null ? "" : progress.trim();
        }

        private static List<String> wrapLines(FontMetrics metrics, String text, int maxWidth, int maxLines)
        {
            final List<String> lines = new ArrayList<>();
            if (text.isEmpty())
            {
                lines.add("");
                return lines;
            }

            final String[] words = text.split("\\s+");
            String current = "";
            for (String word : words)
            {
                final String candidate = current.isEmpty() ? word : current + " " + word;
                if (metrics.stringWidth(candidate) <= maxWidth)
                {
                    current = candidate;
                    continue;
                }

                if (!current.isEmpty())
                {
                    lines.add(current);
                }
                current = trimToWidth(metrics, word, maxWidth);
                if (lines.size() >= maxLines - 1)
                {
                    break;
                }
            }

            if (lines.size() < maxLines && !current.isEmpty())
            {
                lines.add(trimToWidth(metrics, current, maxWidth));
            }

            if (lines.size() > maxLines)
            {
                return lines.subList(0, maxLines);
            }
            return lines;
        }

        private static String trimToWidth(FontMetrics metrics, String text, int maxWidth)
        {
            if (metrics.stringWidth(text) <= maxWidth)
            {
                return text;
            }

            String trimmed = text;
            while (trimmed.length() > 1 && metrics.stringWidth(trimmed + "...") > maxWidth)
            {
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            }
            return trimmed + "...";
        }

        private static class ProofButtonTarget
        {
            private final Rectangle bounds;
            private final ParentsGuildPlugin.BingoBoardCell cell;

            ProofButtonTarget(Rectangle bounds, ParentsGuildPlugin.BingoBoardCell cell)
            {
                this.bounds = bounds;
                this.cell = cell;
            }
        }

        private static class TileTarget
        {
            private final Rectangle bounds;
            private final ParentsGuildPlugin.BingoBoardCell cell;

            TileTarget(Rectangle bounds, ParentsGuildPlugin.BingoBoardCell cell)
            {
                this.bounds = bounds;
                this.cell = cell;
            }
        }

        private static class RouteEndpointTarget
        {
            private final Rectangle bounds;
            private final ParentsGuildPlugin.BoardConnection connection;

            RouteEndpointTarget(Rectangle bounds, ParentsGuildPlugin.BoardConnection connection)
            {
                this.bounds = bounds;
                this.connection = connection;
            }
        }
    }

    private static class DetailsBody extends JPanel implements Scrollable
    {
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 16; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) { return Math.max(16, visible.height - 16); }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    private static class TileDetailsPanel extends JPanel
    {
        private final javax.swing.JTextArea title = new javax.swing.JTextArea("Select a tile");
        private final JLabel type = new JLabel("Click any tile to view its rules and progress.", SwingConstants.CENTER);
        private final JLabel status = new JLabel("", SwingConstants.CENTER);
        private final JLabel progress = new JLabel("", SwingConstants.CENTER);
        private final JLabel artwork = new JLabel("", SwingConstants.CENTER);
        private final javax.swing.JProgressBar progressBar = new javax.swing.JProgressBar(0, 1000);
        private final JPanel progressSummary = new JPanel(new BorderLayout(8, 0));
        private final JPanel noteEditor = new JPanel();
        private final JPanel workerPanel = new JPanel();
        private Map<String, ParentsGuildPlugin.WorkerPresence> displayedWorkers = java.util.Collections.emptyMap();
        private long editorSession = -1;
        private final JPanel pendingProofs = new JPanel()
        {
            @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
        };
        private final JEditorPane details = new JEditorPane();
        private final JScrollPane detailsScroll = new JScrollPane();
        private final JButton workingButton = new JButton("Working on This");
        private final ParentsGuildPlugin plugin;
        private final javax.swing.Timer presenceTimer;
        private final JPanel header;
        private String renderedDetails = "";
        private ParentsGuildPlugin.BingoBoardCell selectedCell;

        TileDetailsPanel(ParentsGuildPlugin plugin)
        {
            this(plugin, () -> {});
        }

        TileDetailsPanel(ParentsGuildPlugin plugin, Runnable closeDetails)
        {
            super(new BorderLayout(0, 8));
            this.plugin = plugin;
            presenceTimer = new javax.swing.Timer(5000, event -> refreshWorkerPresence());
            setBackground(ParentsGuildUi.BACKGROUND);
            setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ParentsGuildUi.BORDER),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)
            ));
            setPreferredSize(new Dimension(270, 0));
            setMinimumSize(new Dimension(230, 0));

            header = new JPanel();
            header.setBackground(ParentsGuildUi.BACKGROUND);
            final JPanel headerActions = new JPanel(new BorderLayout());
            headerActions.setOpaque(false);
            final JButton close = new JButton("Close");
            close.setToolTipText("Close tile details and give the board the full window width.");
            close.addActionListener(event -> closeDetails.run());
            ParentsGuildUi.styleButton(close, false);
            headerActions.add(close, BorderLayout.EAST);
            header.setLayout(new javax.swing.BoxLayout(header, javax.swing.BoxLayout.Y_AXIS));
            title.setAlignmentX(CENTER_ALIGNMENT);
            title.setEditable(false);
            title.setFocusable(false);
            title.setOpaque(false);
            title.setLineWrap(true);
            title.setWrapStyleWord(true);
            title.setFont(new JLabel().getFont());
            ParentsGuildUi.watchWrappedTextWidth(title);
            title.setForeground(ParentsGuildUi.TEXT);
            title.setFont(title.getFont().deriveFont(Font.BOLD, 17F));
            type.setForeground(ParentsGuildUi.MUTED);
            type.setFont(type.getFont().deriveFont(Font.PLAIN, 11F));
            status.setFont(status.getFont().deriveFont(Font.BOLD, 11F));
            progress.setForeground(ParentsGuildUi.ACCENT);
            progress.setFont(progress.getFont().deriveFont(Font.BOLD, 14F));
            progress.setHorizontalAlignment(SwingConstants.RIGHT);
            status.setOpaque(true);
            status.setBackground(ParentsGuildUi.CARD);
            status.setBorder(BorderFactory.createEmptyBorder(2, 5, 2, 5));
            artwork.setAlignmentX(CENTER_ALIGNMENT);
            pendingProofs.setBackground(ParentsGuildUi.BACKGROUND);
            pendingProofs.setLayout(new javax.swing.BoxLayout(pendingProofs, javax.swing.BoxLayout.Y_AXIS));
            pendingProofs.setAlignmentX(LEFT_ALIGNMENT);
            pendingProofs.setVisible(false);
            headerActions.add(title, BorderLayout.CENTER);
            headerActions.setAlignmentX(LEFT_ALIGNMENT);
            header.add(headerActions);
            final JPanel summary = new JPanel(new BorderLayout(8, 0));
            summary.setOpaque(false);
            summary.setAlignmentX(LEFT_ALIGNMENT);
            summary.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
            summary.add(type, BorderLayout.WEST);
            summary.add(status, BorderLayout.EAST);
            header.add(summary);
            final JLabel progressLabel = new JLabel("Progress");
            progressLabel.setForeground(ParentsGuildUi.MUTED);
            progressLabel.setFont(progressLabel.getFont().deriveFont(Font.PLAIN, 11F));
            progressSummary.setOpaque(false);
            progressSummary.setAlignmentX(LEFT_ALIGNMENT);
            progressSummary.setBorder(BorderFactory.createEmptyBorder(0, 0, 5, 0));
            progressSummary.add(progressLabel, BorderLayout.WEST);
            progressSummary.add(progress, BorderLayout.CENTER);
            header.add(progressSummary);
            progressBar.setBorderPainted(false);
            progressBar.setForeground(new Color(92, 169, 105));
            progressBar.setBackground(ParentsGuildUi.CARD);
            progressBar.setPreferredSize(new Dimension(1, 5));
            progressBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 5));
            progressBar.setAlignmentX(LEFT_ALIGNMENT);
            header.add(progressBar);
            header.add(Box.createVerticalStrut(4));
            add(header, BorderLayout.NORTH);

            details.setContentType("text/html");
            details.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true);
            details.setEditable(false);
            details.setOpaque(true);
            details.setBackground(ParentsGuildUi.BACKGROUND);
            details.setForeground(ParentsGuildUi.TEXT);
            details.setBorder(null);
            details.setText("<html><span style='color:#d6d6d6'>Select a tile to view its requirements.</span></html>");
            final DetailsBody body = new DetailsBody();
            body.setLayout(new javax.swing.BoxLayout(body, javax.swing.BoxLayout.Y_AXIS));
            body.setBackground(ParentsGuildUi.BACKGROUND);
            details.setAlignmentX(LEFT_ALIGNMENT);
            details.setMinimumSize(new Dimension(0, 10));
            details.addComponentListener(new java.awt.event.ComponentAdapter()
            {
                private int measuredWidth;
                @Override public void componentResized(java.awt.event.ComponentEvent event)
                {
                    if (details.getWidth() > 0 && details.getWidth() != measuredWidth)
                    {
                        measuredWidth = details.getWidth();
                        resizeDetailsContent();
                    }
                }
            });
            noteEditor.setLayout(new javax.swing.BoxLayout(noteEditor, javax.swing.BoxLayout.Y_AXIS));
            noteEditor.setOpaque(false);
            noteEditor.setAlignmentX(LEFT_ALIGNMENT);
            noteEditor.setVisible(false);
            body.add(noteEditor);
            workerPanel.setLayout(new javax.swing.BoxLayout(workerPanel, javax.swing.BoxLayout.Y_AXIS));
            workerPanel.setOpaque(false);
            workerPanel.setAlignmentX(LEFT_ALIGNMENT);
            workerPanel.setVisible(false);
            body.add(workerPanel);
            body.add(details);
            body.add(pendingProofs);
            detailsScroll.setViewportView(body);
            detailsScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            detailsScroll.setBorder(null);
            detailsScroll.getViewport().setBackground(ParentsGuildUi.BACKGROUND);
            final JPanel rules = new JPanel(new BorderLayout(0, 8));
            rules.setOpaque(false);
            final JLabel rulesHeading = new JLabel("Rules & requirements");
            rulesHeading.setForeground(ParentsGuildUi.MUTED);
            rulesHeading.setFont(rulesHeading.getFont().deriveFont(Font.PLAIN, 11F));
            rules.add(rulesHeading, BorderLayout.NORTH);
            rules.add(detailsScroll, BorderLayout.CENTER);
            add(rules, BorderLayout.CENTER);
            workingButton.setVisible(false);
            ParentsGuildUi.styleButton(workingButton, true);
            workingButton.setToolTipText("Marks your intent only. Everyone can still contribute.");
            workingButton.addActionListener(event -> {
                if (selectedCell != null)
                {
                    workingButton.setEnabled(false);
                    plugin.setBingoTileWorking(selectedCell, !selectedCell.isWorkingByMe(), () -> workingButton.setEnabled(plugin.gameActionsAvailable()));
                }
            });
            final JPanel actions = new JPanel(new ParentsGuildWrapLayout());
            ((ParentsGuildWrapLayout) actions.getLayout()).setVgap(2);
            actions.setOpaque(false);
            actions.setAlignmentX(LEFT_ALIGNMENT);
            actions.add(workingButton);
            header.add(actions);
            final JPanel artworkRow = new JPanel(new BorderLayout());
            artworkRow.setOpaque(false);
            artworkRow.setAlignmentX(LEFT_ALIGNMENT);
            artworkRow.add(artwork, BorderLayout.CENTER);
            header.add(artworkRow);
        }

        void setCompact(boolean compact)
        {
            artwork.setVisible(!compact);
            header.revalidate();
            setMinimumSize(compact ? new Dimension(0, 220) : new Dimension(230, 0));
            revalidate();
        }

        private void resizeDetailsContent()
        {
            final int width = details.getWidth();
            if (width <= 0) return;
            details.setPreferredSize(null);
            details.setSize(width, Short.MAX_VALUE);
            final int height = details.getPreferredSize().height;
            details.setPreferredSize(new Dimension(width, height));
            details.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
            details.revalidate();
        }

        private javax.swing.JTextArea noteField(String label, String value)
        {
            JLabel caption = new JLabel(label);
            noteEditor.add(caption);
            noteEditor.add(Box.createVerticalStrut(4));
            javax.swing.JTextArea field = new javax.swing.JTextArea(value, 3, 12);
            caption.setLabelFor(field);
            field.setOpaque(true);
            field.setBackground(new Color(18, 18, 18));
            field.setForeground(ParentsGuildUi.TEXT);
            field.setCaretColor(ParentsGuildUi.ACCENT);
            field.setBorder(BorderFactory.createEmptyBorder(5, 7, 5, 7));
            field.setLineWrap(true);
            field.setWrapStyleWord(true);
            field.getAccessibleContext().setAccessibleName(label);
            JScrollPane pane = new JScrollPane(field);
            pane.setBorder(BorderFactory.createLineBorder(ParentsGuildUi.BORDER));
            field.addFocusListener(new java.awt.event.FocusAdapter()
            {
                @Override public void focusGained(java.awt.event.FocusEvent event)
                {
                    pane.setBorder(BorderFactory.createLineBorder(ParentsGuildUi.ACCENT));
                }

                @Override public void focusLost(java.awt.event.FocusEvent event)
                {
                    pane.setBorder(BorderFactory.createLineBorder(ParentsGuildUi.BORDER));
                }
            });
            pane.setAlignmentX(LEFT_ALIGNMENT);
            pane.setMaximumSize(new Dimension(Integer.MAX_VALUE, 72));
            noteEditor.add(pane);
            noteEditor.add(Box.createVerticalStrut(8));
            return field;
        }

        void openNotes(ParentsGuildPlugin.BingoBoardCell cell, BoardPanel board)
        {
            if (selectedCell == null || !cell.getTileId().equals(selectedCell.getTileId()) || selectedCell.isCompleted()) return;
            editorSession = plugin.noteSession();
            noteEditor.removeAll();
            noteEditor.setVisible(true);
            detailsScroll.getViewport().setViewPosition(new java.awt.Point());
            if (editorSession < 0)
            {
                noteEditor.add(new JLabel("Connect Discord from Profile first."));
            }
            else
            {
                board.refreshNotes();
                if (board.loadingNotes)
                {
                    noteEditor.add(new JLabel("Loading team notes..."));
                    board.notesReady = () -> {
                        if (noteEditor.isVisible() && editorSession == plugin.noteSession()) openNotes(cell, board);
                    };
                }
                else
                {
                    ParentsGuildPlugin.TileNote note = board.notes.get(cell.getTileId());
                    if (note == null) noteEditor.add(new JLabel(board.noteError == null ? "Notes unavailable for this tile." : "Unable to load notes. Try again."));
                    else editNote(cell, board, note);
                }
            }
            noteEditor.revalidate();
            noteEditor.repaint();
        }

        private void editNote(ParentsGuildPlugin.BingoBoardCell cell, BoardPanel board, ParentsGuildPlugin.TileNote note)
        {
            javax.swing.JTextArea strategy = noteField("Shared notes", note.getStrategy());
            javax.swing.JTextArea help = noteField("Help needed", note.getHelp());
            javax.swing.JCheckBox priority = new javax.swing.JCheckBox("Team priority", note.isPriority());
            if (!cell.isChutesLadders()) noteEditor.add(priority);
            JButton save = new JButton("Save notes");
            ParentsGuildUi.styleButton(save, true);
            noteEditor.add(save);
            JLabel result = new JLabel(" ");
            noteEditor.add(result);
            final long session = editorSession;
            save.addActionListener(event -> {
                if (plugin.noteSession() != session) return;
                ParentsGuildPlugin.TileNote next = new ParentsGuildPlugin.TileNote(strategy.getText().trim(),
                    help.getText().trim(), !cell.isChutesLadders() && priority.isSelected());
                if (next.getStrategy().length() > 1000 || next.getHelp().length() > 1000)
                {
                    result.setText("Limit: 1000 characters per field.");
                    return;
                }
                save.setEnabled(false);
                result.setText("Saving...");
                plugin.saveTileNote(cell.getTileId(), next, () -> {
                    if (board.noteSession == session) board.notes.put(cell.getTileId(), next);
                    result.setText("Saved");
                    save.setEnabled(true);
                    board.repaint();
                }, error -> {
                    result.setText("Not saved. Try again.");
                    save.setEnabled(true);
                });
            });
            SwingUtilities.invokeLater(strategy::requestFocusInWindow);
        }

        void setCell(ParentsGuildPlugin.BingoBoardCell cell)
        {
            final boolean sameVisit = selectedCell != null && cell != null
                && selectedCell.getTileId().equals(cell.getTileId())
                && java.util.Objects.equals(selectedCell.getVisitId(), cell.getVisitId());
            final int previousCaret = sameVisit ? details.getCaretPosition() : 0;
            if (!sameVisit || !cell.getWorkerNames().equals(selectedCell.getWorkerNames()))
            {
                displayedWorkers = java.util.Collections.emptyMap();
                workerPanel.setVisible(false);
            }
            if (!sameVisit || cell.isCompleted() || editorSession != plugin.noteSession())
            {
                noteEditor.setVisible(false);
                noteEditor.removeAll();
            }
            selectedCell = cell;
            workingButton.setVisible(cell != null && cell.isActionable() && !cell.isCompleted()
                && !"blank".equalsIgnoreCase(cell.getTileType()));
            workingButton.setEnabled(plugin.gameActionsAvailable());
            workingButton.setToolTipText(plugin.gameActionsAvailable()
                ? "Marks your intent only. Everyone can still contribute." : "Log in to change your working status.");
            workingButton.setText(cell != null && cell.isWorkingByMe() ? "Stop Working on This" : "Working on This");
            if (cell == null)
            {
                title.setText("Select a tile");
                type.setText("Click any tile to view its rules and progress.");
                status.setText("");
                progress.setText("");
                progressBar.setVisible(false);
                progressSummary.setVisible(false);
                artwork.setIcon(null);
                details.setText("<html><span style='color:#d6d6d6'>Select a tile to view its requirements.</span></html>");
                return;
            }

            title.setText(displayText(cell.getLabel(), "Blank"));
            title.setToolTipText(title.getText());
            ParentsGuildUi.textChanged(title);
            type.setText(tileTypeLabel(cell.getTileType()));
            status.setVisible(!cell.isChutesLadders() || (cell.isPending() && !cell.isCompleted()));
            status.setText(cell.isCompleted() ? "Complete" : (cell.isPending() ? "Pending approval" : "In progress"));
            status.setForeground(cell.isCompleted() ? TICK_COMPLETE : (cell.isPending() ? TICK_PENDING : TEAM_COLOR));
            boolean showProgress = !cell.isChutesLadders() || (cell.isActionable() && !cell.isCompleted());
            progress.setText(showProgress ? displayText(cell.getProgressText(), "") : "");
            progress.setToolTipText(progress.getText());
            progressBar.setVisible(!progress.getText().isEmpty());
            progressSummary.setVisible(!progress.getText().isEmpty());
            progressBar.setValue(tileProgressValue(cell));
            progressBar.setToolTipText("Confirmed progress: " + (progressBar.getValue() / 10D) + "%. Pending progress is not included.");
            artwork.setIcon(scaledArtwork(cell.getBackgroundImage()));
            final String nextDetails = cell.getDetailsText() == null || cell.getDetailsText().trim().isEmpty()
                ? "<html><span style='color:#d6d6d6'>No additional tile details were provided.</span></html>"
                : cell.getDetailsText();
            if (!sameVisit || !nextDetails.equals(renderedDetails))
            {
                details.setText(nextDetails);
                details.setCaretPosition(Math.min(previousCaret, details.getDocument().getLength()));
                renderedDetails = nextDetails;
                resizeDetailsContent();
            }
            refreshWorkerPresence();
        }

        void setPendingProofTasks(List<ParentsGuildPlugin.BingoBoardCell> tasks)
        {
            pendingProofs.removeAll();
            if (tasks != null && !tasks.isEmpty())
            {
                final javax.swing.JTextArea heading = detailsLabel("Earlier tasks awaiting confirmation", TICK_PENDING);
                pendingProofs.add(heading);
                for (ParentsGuildPlugin.BingoBoardCell task : tasks)
                {
                    final JPanel row = new JPanel()
                    {
                        @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
                    };
                    row.setLayout(new javax.swing.BoxLayout(row, javax.swing.BoxLayout.Y_AXIS));
                    row.setOpaque(false);
                    row.setAlignmentX(LEFT_ALIGNMENT);
                    final javax.swing.JTextArea label = detailsLabel("Square " + task.getSquareNumber() + ": " + displayText(task.getLabel(), "Tile"), TEXT_COLOR);
                    final JButton button = new JButton("Add proof");
                    ParentsGuildUi.styleButton(button, false);
                    button.setAlignmentX(LEFT_ALIGNMENT);
                    button.setToolTipText(plugin.gameActionsAvailable()
                        ? "Upload replacement proof for this earlier visit" : "Log in to upload proof for this earlier visit.");
                    button.setEnabled(plugin.gameActionsAvailable());
                    button.addActionListener(event -> plugin.submitBingoTileProof(task));
                    row.add(label);
                    row.add(Box.createVerticalStrut(4));
                    row.add(button);
                    row.add(Box.createVerticalStrut(8));
                    pendingProofs.add(row);
                }
            }
            pendingProofs.setVisible(tasks != null && !tasks.isEmpty());
            revalidate();
            repaint();
        }

        @Override
        public void addNotify()
        {
            super.addNotify();
            presenceTimer.start();
        }

        @Override
        public void removeNotify()
        {
            presenceTimer.stop();
            super.removeNotify();
        }

        private static javax.swing.JTextArea detailsLabel(String text, Color color)
        {
            final javax.swing.JTextArea area = new javax.swing.JTextArea(text);
            area.setFont(new JLabel().getFont());
            area.setEditable(false);
            area.setFocusable(false);
            area.setOpaque(false);
            area.setLineWrap(true);
            area.setWrapStyleWord(true);
            area.setForeground(color);
            area.setAlignmentX(LEFT_ALIGNMENT);
            ParentsGuildUi.watchWrappedTextWidth(area);
            return area;
        }

        private void refreshWorkerPresence()
        {
            final ParentsGuildPlugin.BingoBoardCell cell = selectedCell;
            if (cell == null || cell.getWorkerNames().isEmpty())
            {
                return;
            }
            plugin.loadWorkerPresence(cell, workers -> {
                if (!isDisplayable() || selectedCell != cell || workers.equals(displayedWorkers)) return;
                displayedWorkers = workers;
                workerPanel.removeAll();
                workerPanel.add(detailsLabel("Working on this", HEADER_COLOR));
                workers.forEach((name, presence) -> {
                    final boolean online = presence == ParentsGuildPlugin.WorkerPresence.ONLINE;
                    final boolean unknown = presence == ParentsGuildPlugin.WorkerPresence.UNKNOWN;
                    final Color color = unknown ? new Color(0x999999) : online ? TICK_COMPLETE : new Color(0xe05a5a);
                    final String statusText = unknown ? "Unknown" : online ? "Online" : "Offline";
                    final JLabel worker = new JLabel();
                    worker.putClientProperty("html.disable", Boolean.TRUE);
                    worker.setText(name + " (" + statusText + ")");
                    worker.setAlignmentX(LEFT_ALIGNMENT);
                    worker.setIcon(new javax.swing.Icon()
                    {
                        @Override public int getIconWidth() { return 10; }
                        @Override public int getIconHeight() { return 10; }
                        @Override public void paintIcon(java.awt.Component c, Graphics g, int x, int y)
                        {
                            final Graphics2D dot = (Graphics2D) g.create();
                            try
                            {
                                dot.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                                dot.setColor(color);
                                dot.fillOval(x + 1, y + 1, 8, 8);
                            }
                            finally { dot.dispose(); }
                        }
                    });
                    workerPanel.add(worker);
                });
                workerPanel.add(detailsLabel("Everyone on the team can still contribute.", ParentsGuildUi.MUTED));
                workerPanel.add(Box.createVerticalStrut(8));
                workerPanel.setVisible(true);
                workerPanel.revalidate();
                workerPanel.repaint();
            });
        }

        private static ImageIcon scaledArtwork(BufferedImage image)
        {
            if (image == null)
            {
                return null;
            }
            final int maxSize = 96;
            final double scale = Math.min(maxSize / (double) image.getWidth(), maxSize / (double) image.getHeight());
            final int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
            final int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
            return new ImageIcon(image.getScaledInstance(width, height, Image.SCALE_SMOOTH));
        }

        private static String tileTypeLabel(String tileType)
        {
            final String normalized = displayText(tileType, "").toLowerCase();
            switch (normalized)
            {
                case "metric":
                    return "Metric";
                case "multi_metric":
                    return "Multi metric";
                case "multi_item":
                    return "Multi item";
                case "drop":
                    return "Drop";
                case "manual":
                    return "Manual";
                case "wildcard":
                    return "Wildcard";
                default:
                    return normalized.isEmpty() ? "Tile" : normalized;
            }
        }

        private static String displayText(String value, String fallback)
        {
            final String cleaned = value == null ? "" : value.trim();
            return cleaned.isEmpty() ? fallback : cleaned;
        }
    }
}
