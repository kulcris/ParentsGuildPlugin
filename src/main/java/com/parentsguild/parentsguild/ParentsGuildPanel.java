package com.parentsguild.parentsguild;

import java.awt.BorderLayout;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.ImageIcon;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import net.runelite.client.ui.PluginPanel;

class ParentsGuildPanel extends PluginPanel
{
    private static final int EVENTS_TAB_INDEX = 1;
    private static final Color CARD_BACKGROUND = ParentsGuildUi.CARD;
    private static final Color CARD_BACKGROUND_DEEP = ParentsGuildUi.BACKGROUND;
    private static final Color CARD_BORDER = ParentsGuildUi.BORDER;
    private static final Color HIGHLIGHT = ParentsGuildUi.ACCENT;
    private static final Color MUTED = ParentsGuildUi.MUTED;
    private static final Color GREEN_GLOW = new Color(72, 204, 94);
    private static final ZoneId LOCAL_ZONE = ZoneId.systemDefault();
    private final ParentsGuildPlugin plugin;
    private final JButton refreshButton = new JButton(ParentsGuildUi.refreshIcon());
    private final JButton boardButton = new JButton("Open Board");
    private final JButton updateWomButton = new JButton("Update WOM");
    private final JTabbedPane tabs = new JTabbedPane();
    private final JPanel profilePanel = new FullWidthPanel();
    private final JPanel bingoPanel = new FullWidthPanel();
    private final JScrollPane gameScroll = buildScrollPane(bingoPanel);
    private final JTextArea boardSyncStatus = wrappedTextArea("");
    private final JPanel womEventsPanel = new FullWidthPanel();
    private final JPanel attendancePanel = new FullWidthPanel();
    private final JTabbedPane eventTabs = new JTabbedPane();
    private String currentAnnouncementMarker = "";
    private boolean announcementExpanded;
    private String uiFeedbackSnapshot = "";
    private ParentsGuildPlugin.WomPanelState latestState;
    private Object profileSnapshot;
    private ParentsGuildPlugin.BingoPanelState bingoSnapshot;
    private ParentsGuildPlugin.BingoBoardState boardSnapshot;
    private List<?> eventsSnapshot;
    private Boolean eventsDayFirstDates;
    private Boolean eventsTwentyFourHourTime;
    private long eventsMinute = Long.MIN_VALUE;
    private ParentsGuildPlugin.AttendanceSessionState attendanceSnapshot;
    private Boolean attendancePairingSnapshot;
    private Boolean attendanceCanConnectSnapshot;
    private Boolean attendanceCanRecordSnapshot;
    private String attendancePairingStatusSnapshot;
    private JDialog inboxDialog;
    private JPanel inboxRows;
    private JTextArea inboxStatus;
    private String inboxAccountKey = "";
    private JButton inboxRefreshButton;
    private JButton inboxReadButton;
    private ParentsGuildInboxState inboxSnapshot;
    private long inboxRequestGeneration;
    private final Timer eventCountdownTimer = new Timer(30_000, event -> refreshEventCountdowns());
    private long lastCountdownMinute = Long.MIN_VALUE;

    ParentsGuildPanel(ParentsGuildPlugin plugin)
    {
        super(false);
        this.plugin = plugin;
        eventCountdownTimer.setCoalesce(true);

        setLayout(new BorderLayout());
        setBackground(CARD_BACKGROUND_DEEP);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        final JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));

        final JLabel titleLabel = new JLabel("ParentsGuild");
        titleLabel.setForeground(ParentsGuildUi.TEXT);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 16F));
        titleLabel.setAlignmentX(LEFT_ALIGNMENT);
        refreshButton.getAccessibleContext().setAccessibleName("Refresh");
        ParentsGuildUi.styleButton(refreshButton, false);
        refreshButton.setToolTipText("Refresh");
        refreshButton.setPreferredSize(new Dimension(34, 26));
        refreshButton.setMaximumSize(new Dimension(34, 26));
        refreshButton.addActionListener(event -> {
            plugin.requestWomRefresh(true);
            plugin.retryGameSync();
        });
        boardButton.addActionListener(event -> {
            plugin.toggleBingoBoardOverlay();
            updateBoardButtonLabel();
        });
        ParentsGuildUi.styleButton(boardButton, true);
        boardButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        boardButton.setAlignmentX(LEFT_ALIGNMENT);
        ParentsGuildUi.styleButton(updateWomButton, false);
        updateWomButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        updateWomButton.setToolTipText(plugin.womUpdateTooltip());
        updateWomButton.setEnabled(plugin.canUpdateWomFromBoard());
        updateWomButton.addActionListener(event -> plugin.updateWomFromBoard());

        header.add(titleLabel, BorderLayout.WEST);
        header.add(refreshButton, BorderLayout.EAST);
        final JTextArea feedback = wrappedTextArea("");
        feedback.setForeground(HIGHLIGHT);
        feedback.setVisible(false);
        final JPanel headerContent = new JPanel();
        headerContent.setLayout(new BoxLayout(headerContent, BoxLayout.Y_AXIS));
        headerContent.setOpaque(false);
        headerContent.add(header);
        headerContent.add(feedback);

        profilePanel.setLayout(new BoxLayout(profilePanel, BoxLayout.Y_AXIS));
        bingoPanel.setLayout(new BoxLayout(bingoPanel, BoxLayout.Y_AXIS));
        womEventsPanel.setLayout(new BoxLayout(womEventsPanel, BoxLayout.Y_AXIS));
        attendancePanel.setLayout(new BoxLayout(attendancePanel, BoxLayout.Y_AXIS));

        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.addTab("Profile", buildScrollPane(profilePanel));
        eventTabs.setTabLayoutPolicy(JTabbedPane.WRAP_TAB_LAYOUT);
        final JPanel upcomingPanel = new JPanel(new BorderLayout(0, 8));
        upcomingPanel.setOpaque(false);
        final JButton hostEventButton = new JButton("Request to Host Event");
        ParentsGuildUi.styleButton(hostEventButton, true);
        hostEventButton.addActionListener(e -> plugin.openWebsiteHostEventRequest());
        upcomingPanel.add(hostEventButton, BorderLayout.NORTH);
        upcomingPanel.add(buildScrollPane(womEventsPanel), BorderLayout.CENTER);
        eventTabs.addTab("Upcoming", upcomingPanel);
        eventTabs.setToolTipTextAt(0, "Upcoming events");
        eventTabs.addTab("Attendance", buildScrollPane(attendancePanel));
        eventTabs.setToolTipTextAt(1, "Take Attendance");
        eventTabs.setSelectedIndex(0);
        tabs.addTab("Events", eventTabs);

        add(headerContent, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
    }

    @Override
    public void addNotify()
    {
        super.addNotify();
        eventCountdownTimer.start();
    }

    @Override
    public void removeNotify()
    {
        eventCountdownTimer.stop();
        super.removeNotify();
    }

    private void refreshEventCountdowns()
    {
        if (!isShowing()) return;
        final long minute = Instant.now().truncatedTo(ChronoUnit.MINUTES).toEpochMilli();
        if (minute != lastCountdownMinute && latestState != null)
        {
            lastCountdownMinute = minute;
            updateState(latestState);
        }
    }

    // Panel refresh

    void updateState(ParentsGuildPlugin.WomPanelState state)
    {
        latestState = state;
        final String feedbackText = plugin.sidebarFeedback();
        if (!Objects.equals(uiFeedbackSnapshot, feedbackText))
        {
            uiFeedbackSnapshot = feedbackText;
            final JPanel headerContent = (JPanel) getComponent(0);
            final JTextArea feedback = (JTextArea) headerContent.getComponent(1);
            feedback.setText(feedbackText);
            feedback.setVisible(!feedbackText.isEmpty());
            ParentsGuildUi.textChanged(feedback);
            headerContent.revalidate();
        }
        boardSyncStatus.setText(conditionalBoardSyncGuidance(plugin.boardSyncStatus()));
        ParentsGuildUi.textChanged(boardSyncStatus);
        boardSyncStatus.setToolTipText("Refresh retries website board sync. Update WOM refreshes account progress. "
            + plugin.boardSyncTimestampTooltip());
        gameScroll.setColumnHeaderView(boardSyncStatus);
        refreshButton.setToolTipText("Refresh / retry board sync and timed-out proof");
        refreshButton.setEnabled(!state.isLoading());
        updateBoardButtonLabel();
        updateWomButton.setToolTipText(plugin.womUpdateTooltip());
        updateWomButton.setEnabled(plugin.canUpdateWomFromBoard());

        currentAnnouncementMarker = announcementMarker(state.getAnnouncement());
        final boolean announcementUnseen = !currentAnnouncementMarker.isEmpty()
            && !currentAnnouncementMarker.equals(plugin.lastSeenAnnouncementMarker());
        final boolean discordConnected = plugin.isAttendancePairingConfigured();
        final boolean canConnectDiscord = plugin.canConnectAttendanceDiscord();
        final String discordStatus = plugin.attendancePairingStatus();
        final boolean canUseConnectedWebsite = plugin.canUseConnectedWebsite();
        final int unreadNotifications = plugin.unreadPluginNotifications();
        final String accountKey = plugin.connectedWebsiteAccountKey();
        if (!canUseConnectedWebsite || !Objects.equals(inboxAccountKey, accountKey))
        {
            clearPluginInbox();
        }
        inboxAccountKey = accountKey;
        final Object nextProfileSnapshot = Arrays.asList(state.getClanProfile(), state.getAnnouncement(),
            state.getQuickLinks(), currentAnnouncementMarker, announcementUnseen, discordConnected,
            canConnectDiscord, discordStatus, canUseConnectedWebsite, unreadNotifications,
            plugin.useDayFirstDates(), plugin.useTwentyFourHourTime());
        if (!Objects.equals(profileSnapshot, nextProfileSnapshot))
        {
            profilePanel.removeAll();
            profilePanel.add(buildClanProfileCard(state.getClanProfile()));
            profilePanel.add(Box.createVerticalStrut(8));
            profilePanel.add(buildDiscordConnectionButton());
            profilePanel.add(Box.createVerticalStrut(8));
            profilePanel.add(buildNotificationActions(canUseConnectedWebsite, unreadNotifications));
            profilePanel.add(Box.createVerticalStrut(8));
            announcementExpanded = announcementUnseen || announcementExpanded;
            profilePanel.add(buildAnnouncementCard(state.getAnnouncement(), announcementUnseen));
            profilePanel.add(Box.createVerticalStrut(8));
            profilePanel.add(buildQuickLinksCard(state.getQuickLinks(), state.getClanProfile()));
            profileSnapshot = nextProfileSnapshot;
            profilePanel.revalidate();
            profilePanel.repaint();
        }

        final ParentsGuildPlugin.BingoBoardState board = plugin.getBingoBoardState();
        final int gameTab = tabs.indexOfComponent(gameScroll);
        if (board.isVisible())
        {
            if (!Objects.equals(bingoSnapshot, state.getBingo()) || !Objects.equals(boardSnapshot, board))
            {
                bingoPanel.removeAll();
                bingoPanel.add(buildBingoCard(state.getBingo(), board));
                bingoSnapshot = state.getBingo();
                boardSnapshot = board;
                bingoPanel.revalidate();
                bingoPanel.repaint();
            }
            if (gameTab < 0)
            {
                tabs.addTab(board.isChutesLadders() ? "S&L" : board.gameLabel(), gameScroll);
            }
            else
            {
                tabs.setTitleAt(gameTab, board.isChutesLadders() ? "S&L" : board.gameLabel());
            }
            tabs.setForegroundAt(tabs.indexOfComponent(gameScroll), HIGHLIGHT);
        }
        else if (gameTab >= 0)
        {
            tabs.removeTabAt(gameTab);
            bingoPanel.removeAll();
            bingoSnapshot = null;
            boardSnapshot = board;
        }

        final List<ParentsGuildPlugin.CompetitionView> competitions = state.getCompetitions();
        final List<ParentsGuildPlugin.UpcomingEventState> upcomingEvents = state.getUpcomingEvents();
        final boolean dayFirstDates = plugin.useDayFirstDates();
        final boolean twentyFourHourTime = plugin.useTwentyFourHourTime();
        final long minute = Instant.now().truncatedTo(ChronoUnit.MINUTES).toEpochMilli();
        final List<?> nextEventsSnapshot = Arrays.asList(
            upcomingEvents == null ? null : new ArrayList<>(upcomingEvents), new ArrayList<>(competitions));
        final boolean eventsChanged = !Objects.equals(eventsSnapshot, nextEventsSnapshot)
            || !Objects.equals(eventsDayFirstDates, dayFirstDates)
            || !Objects.equals(eventsTwentyFourHourTime, twentyFourHourTime)
            || eventsMinute != minute;
        tabs.setTitleAt(EVENTS_TAB_INDEX, "Events");
        if (eventsChanged)
        {
            womEventsPanel.removeAll();
            final boolean hasEventData = (upcomingEvents != null && !upcomingEvents.isEmpty()) || !competitions.isEmpty();
            if (!hasEventData)
            {
                womEventsPanel.add(buildEmptyState(state.isLoading()));
            }
            else
            {
                final Set<Integer> matchedCompetitionIds = new HashSet<>();
                if (upcomingEvents != null)
                {
                    for (ParentsGuildPlugin.UpcomingEventState event : upcomingEvents)
                    {
                        final ParentsGuildPlugin.CompetitionView match = findMatchingCompetition(event, competitions);
                        if (match != null)
                        {
                            matchedCompetitionIds.add(match.getId());
                        }
                        womEventsPanel.add(buildEventCard(event, match));
                        womEventsPanel.add(Box.createVerticalStrut(8));
                    }
                }
                for (ParentsGuildPlugin.CompetitionView competition : competitions)
                {
                    if (!matchedCompetitionIds.contains(competition.getId()))
                    {
                        womEventsPanel.add(buildCompetitionCard(competition));
                        womEventsPanel.add(Box.createVerticalStrut(8));
                    }
                }
            }
        eventsSnapshot = nextEventsSnapshot;
        eventsDayFirstDates = dayFirstDates;
        eventsTwentyFourHourTime = twentyFourHourTime;
        eventsMinute = minute;
        womEventsPanel.revalidate();
        womEventsPanel.repaint();
        }

        updateAttendanceState();
    }

    static String conditionalBoardSyncGuidance(String status)
    {
        final String value = status == null ? "" : status.trim();
        final String lower = value.toLowerCase(Locale.ROOT);
        if (lower.contains("failed") || lower.contains("not synced") || lower.contains("stale"))
        {
            return value + " Select Refresh to retry the website board sync.";
        }
        return value;
    }

    void updateAttendanceState()
    {
        final ParentsGuildPlugin.AttendanceSessionState session = plugin.attendanceSessionState();
        final boolean canRecord = plugin.gameActionsAvailable();
        final boolean discordConnected = plugin.isAttendancePairingConfigured();
        final boolean canConnectDiscord = plugin.canConnectAttendanceDiscord();
        final String pairingStatus = plugin.attendancePairingStatus();
        if (Objects.equals(attendanceSnapshot, session)
            && Objects.equals(attendancePairingSnapshot, discordConnected)
            && Objects.equals(attendanceCanConnectSnapshot, canConnectDiscord)
            && Objects.equals(attendanceCanRecordSnapshot, canRecord)
            && Objects.equals(attendancePairingStatusSnapshot, pairingStatus))
        {
            return;
        }
        attendancePanel.removeAll();
        final JPanel card = baseCard("Take Attendance");
        final List<ParentsGuildPlugin.AttendanceMemberState> members = new ArrayList<>(session.getMembersByRsn().values());
        final JButton startButton = new JButton(session.isActive() ? "Attendance Running"
            : members.isEmpty() ? "Start Attendance" : "Resume Attendance");
        final boolean submitPrimary = !members.isEmpty();
        ParentsGuildUi.styleButton(startButton, !submitPrimary);
        startButton.setAlignmentX(LEFT_ALIGNMENT);
        startButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        startButton.setEnabled(session.isActive() || canRecord);
        startButton.setToolTipText(session.isActive() ? "Stop recording and keep the collected roster."
            : canRecord ? "Record active clan members visible in your area." : "Log in to start or resume attendance.");
        startButton.addActionListener(event -> {
            if (!session.isActive())
            {
                if (members.isEmpty())
                {
                    plugin.startAttendanceTracking();
                }
                else
                {
                    plugin.resumeAttendanceTracking();
                }
                return;
            }
            final int choice = JOptionPane.showConfirmDialog(
                this,
                ParentsGuildUi.dialogMessage("Stop tracking visible members? The collected roster will be kept so you can still copy or submit it."),
                "Stop Attendance",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE
            );
            if (choice == JOptionPane.YES_OPTION)
            {
                plugin.stopAttendanceTracking();
            }
        });
        card.add(startButton);
        if (!session.isActive() && !members.isEmpty())
        {
            final JButton newSession = new JButton("Start New Session");
            ParentsGuildUi.styleButton(newSession, false);
            newSession.setAlignmentX(LEFT_ALIGNMENT);
            newSession.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
            newSession.setEnabled(canRecord);
            newSession.setToolTipText(canRecord ? "Start over after confirming that the saved roster can be discarded." : "Log in to start a new session.");
            newSession.addActionListener(event -> {
                final int choice = JOptionPane.showConfirmDialog(this,
                    ParentsGuildUi.dialogMessage("Discard the stopped attendance roster and start a new session?"),
                    "Start New Attendance Session", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (choice == JOptionPane.YES_OPTION)
                {
                    plugin.startNewAttendanceTracking(session.getStartedAt());
                }
            });
            card.add(newSession);
        }
        card.add(Box.createVerticalStrut(6));

        members.sort((left, right) -> left.getFirstSeenAt().compareTo(right.getFirstSeenAt()));
        card.add(wrapMutedLine(session.isActive()
            ? canRecord ? "Recording" : "Tracking paused while logged out."
            : members.isEmpty()
                ? "Start a session to record visible active clan members."
                : "Stopped. " + members.size() + " tracked; submit attendance when ready."));
        card.add(Box.createVerticalStrut(6));
        card.add(profileLine("Tracked", String.valueOf(members.size())));

        final JButton submitButton = new JButton("Submit Attendance");
        submitButton.setAlignmentX(LEFT_ALIGNMENT);
        submitButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        submitButton.setEnabled(discordConnected && !members.isEmpty());
        submitButton.setToolTipText(!discordConnected ? "Connect Discord from Profile before submitting."
            : members.isEmpty() ? "Record at least one clan member first." : "Send this roster for admin approval.");
        ParentsGuildUi.styleButton(submitButton, submitPrimary);
        submitButton.addActionListener(event -> openAttendanceSubmission(session));
        card.add(Box.createVerticalStrut(8));
        card.add(submitButton);
        if (!discordConnected || members.isEmpty())
        {
            card.add(wrapMutedLine(!discordConnected
                ? "Connect Discord from Profile to submit attendance."
                : "Start attendance and record at least one member before submitting."));
        }

        if (!members.isEmpty())
        {
            card.add(Box.createVerticalStrut(10));
            for (ParentsGuildPlugin.AttendanceMemberState member : members)
            {
                final JPanel row = new JPanel(new BorderLayout(6, 0));
                row.setOpaque(false);
                row.setAlignmentX(LEFT_ALIGNMENT);
                final JLabel name = new JLabel(member.getRsn());
                name.setForeground(ParentsGuildUi.TEXT);
                final JLabel lastSeen = new JLabel(formatAttendanceTime(member.getLastSeenAt()));
                lastSeen.setFont(lastSeen.getFont().deriveFont(11F));
                lastSeen.setForeground(MUTED);
                final String tooltip = member.getRsn() + ": first seen " + formatAttendanceTime(member.getFirstSeenAt())
                    + "; last seen " + formatAttendanceTime(member.getLastSeenAt());
                name.setToolTipText(tooltip);
                lastSeen.setToolTipText(tooltip);
                row.add(name, BorderLayout.CENTER);
                row.add(lastSeen, BorderLayout.EAST);
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height + 4));
                card.add(row);
            }
            final JPanel listFooter = new JPanel(new BorderLayout());
            listFooter.setOpaque(false);
            listFooter.setAlignmentX(LEFT_ALIGNMENT);
            listFooter.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
            final JButton copy = iconButton("", "Copy attendance", () -> copyAttendance(session));
            copy.setIcon(ParentsGuildUi.clipboardIcon());
            listFooter.add(copy, BorderLayout.EAST);
            card.add(listFooter);
        }
        attendancePanel.add(card);
        attendanceSnapshot = session;
        attendancePairingSnapshot = discordConnected;
        attendanceCanConnectSnapshot = canConnectDiscord;
        attendanceCanRecordSnapshot = canRecord;
        attendancePairingStatusSnapshot = pairingStatus;
        attendancePanel.revalidate();
        attendancePanel.repaint();
    }

    private JPanel buildDiscordConnectionButton()
    {
        final boolean connected = plugin.isAttendancePairingConfigured();
        final String status = plugin.attendancePairingStatus();
        final JButton button = new JButton(connected ? "Discord Connected" : "Connect Discord");
        ParentsGuildUi.styleConnectionButton(button, connected);
        button.setAlignmentX(LEFT_ALIGNMENT);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        button.setEnabled(plugin.canConnectAttendanceDiscord());
        button.addActionListener(event -> {
            if (!connected)
            {
                plugin.startAttendanceDiscordPairing();
            }
        });
        button.setToolTipText(connected ? "Discord is connected for attendance submissions and member website sign-in." : status);
        final JPanel pairing = new JPanel();
        pairing.setLayout(new BoxLayout(pairing, BoxLayout.Y_AXIS));
        pairing.setOpaque(false);
        pairing.setAlignmentX(LEFT_ALIGNMENT);
        pairing.add(button);
        if (!connected)
        {
            pairing.add(wrapMutedLine(pairingGuidance(status, false)));
        }
        return pairing;
    }

    private JPanel buildNotificationActions(boolean enabled, int unreadCount)
    {
        final JPanel actions = new JPanel();
        actions.setLayout(new BoxLayout(actions, BoxLayout.Y_AXIS));
        actions.setOpaque(false);
        actions.setAlignmentX(LEFT_ALIGNMENT);
        final JButton notifications = new JButton(unreadCount > 0 ? "Notifications (" + unreadCount + ")" : "Notifications");
        ParentsGuildUi.styleButton(notifications, false);
        notifications.setAlignmentX(LEFT_ALIGNMENT);
        notifications.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        notifications.setEnabled(enabled);
        notifications.addActionListener(event -> showPluginInbox());
        actions.add(notifications);
        return actions;
    }

    private void showPluginInbox()
    {
        if (!plugin.canUseConnectedWebsite())
        {
            clearPluginInbox();
            return;
        }
        final String accountKey = plugin.connectedWebsiteAccountKey();
        if (!Objects.equals(inboxAccountKey, accountKey)) clearPluginInbox();
        inboxAccountKey = accountKey;
        if (!plugin.canUseConnectedWebsite())
        {
            clearPluginInbox();
            return;
        }
        if (inboxDialog == null || !inboxDialog.isDisplayable())
        {
            if (inboxRows != null) inboxRows.removeAll();
            inboxSnapshot = null;
            ++inboxRequestGeneration;
            inboxDialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Notifications", Dialog.ModalityType.MODELESS);
            inboxDialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            inboxDialog.setLayout(new BorderLayout(8, 8));
            inboxDialog.getContentPane().setBackground(CARD_BACKGROUND_DEEP);
            inboxDialog.getRootPane().setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
            inboxRows = new FullWidthPanel();
            inboxRows.setLayout(new BoxLayout(inboxRows, BoxLayout.Y_AXIS));
            inboxStatus = wrapLabel("Loading notifications...");
            inboxStatus.setForeground(MUTED);
            inboxStatus.setAlignmentX(LEFT_ALIGNMENT);
            inboxRefreshButton = new JButton("Refresh");
            inboxReadButton = new JButton("Mark all read");
            final JButton close = new JButton("Close");
            ParentsGuildUi.styleButton(inboxRefreshButton, false);
            ParentsGuildUi.styleButton(inboxReadButton, false);
            ParentsGuildUi.styleButton(close, false);
            inboxRefreshButton.addActionListener(event -> loadInbox());
            inboxReadButton.addActionListener(event -> markInboxRead());
            close.addActionListener(event -> inboxDialog.dispose());
            final JPanel header = new JPanel();
            header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
            header.setOpaque(false);
            header.add(inboxStatus);
            header.add(Box.createVerticalStrut(6));
            final JPanel controls = new JPanel(new ParentsGuildWrapLayout());
            controls.setOpaque(false);
            controls.setAlignmentX(LEFT_ALIGNMENT);
            controls.add(inboxRefreshButton);
            controls.add(inboxReadButton);
            controls.add(close);
            header.add(controls);
            inboxDialog.add(header, BorderLayout.NORTH);
            inboxDialog.add(buildScrollPane(inboxRows), BorderLayout.CENTER);
            inboxDialog.setSize(520, 520);
            inboxDialog.setMinimumSize(new Dimension(360, 320));
            inboxDialog.setLocationRelativeTo(this);
            setInboxLoading(true);
        }
        inboxDialog.setVisible(true);
        loadInbox();
    }

    private void loadInbox()
    {
        final JDialog dialog = inboxDialog;
        if (dialog == null || !dialog.isDisplayable()) return;
        final long generation = ++inboxRequestGeneration;
        setInboxLoading(true);
        plugin.loadPluginInbox(snapshot -> onInboxSuccess(dialog, generation, snapshot),
            error -> onInboxFailure(dialog, generation, error));
    }

    private void markInboxRead()
    {
        final JDialog dialog = inboxDialog;
        final ParentsGuildInboxState displayed = inboxSnapshot;
        if (dialog == null || !dialog.isDisplayable() || displayed == null || displayed.getItems().isEmpty()) return;
        final long generation = ++inboxRequestGeneration;
        setInboxLoading(true);
        plugin.markPluginInboxRead(displayed.getThroughId(), snapshot -> onInboxSuccess(dialog, generation, snapshot),
            error -> onInboxFailure(dialog, generation, error));
    }

    private void dismissNotification(ParentsGuildInboxState.Item item)
    {
        final JDialog dialog = inboxDialog;
        if (dialog == null || !dialog.isDisplayable() || !inboxRefreshButton.isEnabled()) return;
        final long generation = ++inboxRequestGeneration;
        setInboxLoading(true);
        plugin.dismissNotification(item.getId(), snapshot -> onInboxSuccess(dialog, generation, snapshot),
            error -> onInboxFailure(dialog, generation, error));
    }

    private void onInboxSuccess(JDialog dialog, long generation, ParentsGuildInboxState snapshot)
    {
        SwingUtilities.invokeLater(() -> {
            if (!isCurrentInboxRequest(dialog, generation)) return;
            inboxSnapshot = snapshot;
            renderInbox(snapshot);
            setInboxLoading(false);
        });
    }

    private void onInboxFailure(JDialog dialog, long generation, String error)
    {
        SwingUtilities.invokeLater(() -> {
            if (!isCurrentInboxRequest(dialog, generation)) return;
            inboxStatus.setText(error == null || error.trim().isEmpty() ? "Could not load notifications. Try again." : error);
            inboxStatus.setForeground(new Color(220, 120, 110));
            setInboxLoading(false);
        });
    }

    private boolean isCurrentInboxRequest(JDialog dialog, long generation)
    {
        return dialog != null && inboxDialog == dialog && dialog.isDisplayable()
            && generation == inboxRequestGeneration && plugin.canUseConnectedWebsite();
    }

    private void clearPluginInbox()
    {
        if (inboxDialog == null && inboxSnapshot == null && inboxRows == null && inboxStatus == null) return;
        ++inboxRequestGeneration;
        if (inboxDialog != null)
        {
            inboxDialog.dispose();
            inboxDialog = null;
        }
        inboxSnapshot = null;
        if (inboxRows != null)
        {
            inboxRows.removeAll();
            inboxRows.revalidate();
            inboxRows.repaint();
        }
        inboxRows = null;
        inboxStatus = null;
        inboxRefreshButton = null;
        inboxReadButton = null;
    }

    private void setInboxLoading(boolean loading)
    {
        if (inboxRefreshButton == null) return;
        inboxRefreshButton.setEnabled(!loading);
        inboxReadButton.setEnabled(!loading && inboxSnapshot != null && !inboxSnapshot.getItems().isEmpty());
        if (loading)
        {
            inboxStatus.setText("Loading notifications...");
            inboxStatus.setForeground(MUTED);
        }
    }

    private void renderInbox(ParentsGuildInboxState snapshot)
    {
        inboxRows.removeAll();
        if (snapshot == null || snapshot.getItems().isEmpty())
        {
            inboxRows.add(wrapLabel("No notifications."));
        }
        else
        {
            final List<ParentsGuildInboxState.Item> items = new ArrayList<>(snapshot.getItems());
            items.sort(Comparator.comparing(item -> parseEventInstant(item.getCreatedAt()),
                Comparator.nullsLast(Comparator.reverseOrder())));
            for (ParentsGuildInboxState.Item item : items)
            {
                inboxRows.add(buildInboxRow(item));
                inboxRows.add(Box.createVerticalStrut(8));
            }
        }
        inboxStatus.setText(" " + (snapshot == null ? 0 : snapshot.getUnreadCount()) + " unread");
        inboxStatus.setForeground(MUTED);
        inboxRows.revalidate();
        inboxRows.repaint();
    }

    private JPanel buildInboxRow(ParentsGuildInboxState.Item item)
    {
        final JPanel row = new JPanel()
        {
            @Override public Dimension getMaximumSize()
            {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        row.setLayout(new BoxLayout(row, BoxLayout.Y_AXIS));
        row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CARD_BORDER),
            BorderFactory.createEmptyBorder(9, 10, 9, 10)));
        row.setBackground(CARD_BACKGROUND);
        row.setAlignmentX(LEFT_ALIGNMENT);
        final JTextArea title = wrapLabel(item.getTitle() == null || item.getTitle().isEmpty() ? "Notification" : item.getTitle());
        title.setForeground(HIGHLIGHT);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 13F));
        title.setAlignmentX(LEFT_ALIGNMENT);
        final JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        header.setAlignmentX(LEFT_ALIGNMENT);
        header.add(title, BorderLayout.CENTER);
        final JPanel actions = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 4, 0));
        actions.setOpaque(false);
        if (item.getTarget() != null && !item.getTarget().trim().isEmpty())
        {
            actions.add(linkButton("Open", () -> plugin.openPluginNotification(item)));
        }
        final JButton dismiss = iconButton("X", "Dismiss notification", () -> dismissNotification(item));
        dismiss.setPreferredSize(new Dimension(24, 24));
        dismiss.setBorder(BorderFactory.createEmptyBorder());
        actions.add(dismiss);
        header.add(actions, BorderLayout.EAST);
        row.add(header);
        final JTextArea message = wrappedTextArea(item.getMessage() == null ? "" : item.getMessage());
        message.setAlignmentX(LEFT_ALIGNMENT);
        row.add(Box.createVerticalStrut(4));
        row.add(message);
        final String created = readableInboxDate(item.getCreatedAt());
        if (!created.isEmpty())
        {
            row.add(Box.createVerticalStrut(5));
            final JTextArea date = wrapMutedLine(created);
            date.setForeground(MUTED);
            date.setFont(date.getFont().deriveFont(11F));
            date.setAlignmentX(LEFT_ALIGNMENT);
            row.add(date);
        }
        return row;
    }

    private static String readableInboxDate(String value)
    {
        if (value == null || value.trim().isEmpty()) return "";
        try
        {
            return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(LOCAL_ZONE).format(Instant.parse(value));
        }
        catch (RuntimeException ignored)
        {
            try
            {
                return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(LOCAL_ZONE)
                    .format(OffsetDateTime.parse(value).toInstant());
            }
            catch (RuntimeException ignoredAgain)
            {
                return value;
            }
        }
    }

    static String pairingGuidance(String status, boolean connected)
    {
        if (connected) return "";
        final String normalized = status == null ? "" : status.toLowerCase(Locale.ROOT);
        if (normalized.contains("check") && normalized.contains("saved")) return "Checking saved connection. Wait for verification to finish.";
        if (normalized.contains("approval") || normalized.contains("dm")) return "Pending approval. Check Discord DMs or the clan bot channel. Approval enables attendance submissions and member website sign-in. Only approve if you just clicked Connect Discord in your own RuneLite client; deny unexpected requests.";
        if (normalized.contains("revok") || normalized.contains("denied") || normalized.contains("expired")) return "Connection needs attention. Start a new Discord pairing request.";
        if (normalized.contains("log in")) return "Log into your game account before connecting Discord.";
        if (normalized.contains("url")) return "Set the existing Website base URL in plugin settings before connecting.";
        return "Not connected. Select Connect Discord for attendance submissions and member website sign-in. Only approve requests you started in your own RuneLite client; deny unexpected requests.";
    }

    static String readableAttendanceError(String message)
    {
        final String value = message == null ? "" : message.trim();
        final String lower = value.toLowerCase(Locale.ROOT);
        if (lower.contains("sql") || lower.contains("sqlstate") || lower.contains("syntax error") || lower.contains("stack trace"))
        {
            return "The website could not save this attendance submission. Your form is still here; please try again later.";
        }
        return value.isEmpty() ? "Attendance submission failed. Your form is still here; please try again." : value;
    }

    private void copyAttendance(ParentsGuildPlugin.AttendanceSessionState session)
    {
        final String attendance = attendancePaste(session);
        try
        {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(attendance), null);
            plugin.showUiFeedback("Attendance copied to the clipboard.");
        }
        catch (RuntimeException ex)
        {
            plugin.showUiFeedback("Clipboard unavailable. Select and copy the roster manually.");
        }
    }

    private void openAttendanceSubmission(ParentsGuildPlugin.AttendanceSessionState session)
    {
        final String roster = attendancePaste(session);
        if (roster.isEmpty())
        {
            return;
        }

        final JDialog dialog = new JDialog(
            SwingUtilities.getWindowAncestor(this),
            "Submit Attendance",
            Dialog.ModalityType.APPLICATION_MODAL
        );
        final JPanel form = new JPanel();
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        final JLabel heading = sectionLabel("Event attendance");
        form.add(heading);
        form.add(Box.createVerticalStrut(14));

        final JTextField eventName = new JTextField();
        final JComboBox<String> eventType = new JComboBox<>(new String[] {"Social", "Other"});
        final JTextField hostedBy = new JTextField(plugin.attendanceSubmitterRsn());
        plugin.loadAttendanceSubmitterRsn(rsn -> {
            if (dialog.isDisplayable() && hostedBy.getText().trim().isEmpty())
            {
                hostedBy.setText(rsn);
            }
        });
        final JTextArea attendees = new JTextArea(roster, 10, 32);
        attendees.setMargin(new java.awt.Insets(8, 10, 8, 10));
        final JTextArea status = wrappedTextArea("");
        status.setForeground(MUTED);
        status.setAlignmentX(LEFT_ALIGNMENT);
        status.setPreferredSize(new Dimension(1, 0));
        status.setMaximumSize(new Dimension(Integer.MAX_VALUE, 0));
        status.setVisible(false);

        addAttendanceField(form, "Event name", eventName);
        addAttendanceField(form, "Event type", eventType);
        addAttendanceField(form, "Hosted by", hostedBy);
        final JLabel rosterLabel = new JLabel("Attendance roster");
        rosterLabel.setAlignmentX(LEFT_ALIGNMENT);
        form.add(rosterLabel);
        form.add(Box.createVerticalStrut(5));
        final JScrollPane rosterScroll = new JScrollPane(attendees);
        rosterScroll.setAlignmentX(LEFT_ALIGNMENT);
        rosterScroll.setPreferredSize(new Dimension(400, 170));
        rosterScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        form.add(rosterScroll);
        form.add(Box.createVerticalStrut(8));
        form.add(status);

        final JPanel actions = new JPanel();
        actions.setLayout(new BoxLayout(actions, BoxLayout.X_AXIS));
        actions.setAlignmentX(LEFT_ALIGNMENT);
        actions.setOpaque(false);
        final JButton submit = new JButton("Submit for Approval");
        final JButton cancel = new JButton("Cancel");
        cancel.addActionListener(event -> dialog.dispose());
        submit.addActionListener(event -> {
            if (eventName.getText().trim().isEmpty() || hostedBy.getText().trim().isEmpty() || attendees.getText().trim().isEmpty())
            {
                status.setText("Complete event name, hosted by, and attendee roster before submitting.");
                status.setVisible(true);
                status.setPreferredSize(new Dimension(1, 48));
                status.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
                form.revalidate();
                return;
            }
            submit.setEnabled(false);
            status.setText("Submitting attendance for approval...");
            status.setVisible(true);
            plugin.submitAttendanceRequest(new ParentsGuildPlugin.AttendanceSubmission(
                eventName.getText().trim(),
                String.valueOf(eventType.getSelectedItem()),
                hostedBy.getText().trim(),
                attendees.getText()
            ), onEdt(message -> {
                cancel.setText("Close");
                submit.setText("Submitted");
                status.setText(message);
                status.setVisible(true);
                status.setPreferredSize(new Dimension(1, 48));
                form.revalidate();
                plugin.stopAttendanceTracking(session.getStartedAt());
            }), onEdt(message -> {
                submit.setEnabled(true);
                status.setText(readableAttendanceError(message));
                status.setVisible(true);
                status.setPreferredSize(new Dimension(1, 48));
                status.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
                form.revalidate();
            }));
        });
        actions.add(cancel);
        actions.add(Box.createHorizontalGlue());
        actions.add(submit);
        ParentsGuildUi.styleButton(submit, true);
        ParentsGuildUi.styleButton(cancel, false);
        actions.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        form.add(Box.createVerticalStrut(14));
        form.add(actions);

        dialog.setContentPane(form);
        dialog.pack();
        dialog.setMinimumSize(new Dimension(320, dialog.getHeight()));
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private static void addAttendanceField(JPanel form, String label, java.awt.Component component)
    {
        final JLabel fieldLabel = new JLabel(label);
        fieldLabel.setAlignmentX(LEFT_ALIGNMENT);
        if (component instanceof javax.swing.JComponent)
        {
            ((javax.swing.JComponent) component).setAlignmentX(LEFT_ALIGNMENT);
        }
        component.setPreferredSize(new Dimension(component.getPreferredSize().width, 30));
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        if (component instanceof JTextField)
        {
            ((JTextField) component).setMargin(new java.awt.Insets(4, 8, 4, 8));
        }
        form.add(fieldLabel);
        form.add(Box.createVerticalStrut(5));
        form.add(component);
        form.add(Box.createVerticalStrut(12));
    }

    private static String attendancePaste(ParentsGuildPlugin.AttendanceSessionState session)
    {
        final List<ParentsGuildPlugin.AttendanceMemberState> members = new ArrayList<>(session.getMembersByRsn().values());
        members.sort((left, right) -> left.getFirstSeenAt().compareTo(right.getFirstSeenAt()));
        final List<String> lines = new ArrayList<>();
        for (ParentsGuildPlugin.AttendanceMemberState member : members)
        {
            lines.add(member.getRsn() + " | " + formatAttendanceTime(member.getFirstSeenAt()) + " - " + formatAttendanceTime(member.getLastSeenAt()));
        }
        return String.join("\n", lines);
    }

    private static String formatAttendanceTime(Instant instant)
    {
        return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).withZone(LOCAL_ZONE).format(instant);
    }

    private void updateBoardButtonLabel()
    {
        boardButton.setText(plugin.isBingoBoardOverlayEnabled() ? "Close Board" : "Open Board");
    }

    private static JScrollPane buildScrollPane(JPanel panel)
    {
        panel.setBackground(CARD_BACKGROUND_DEEP);
        final JScrollPane scrollPane = new JScrollPane(panel);
        scrollPane.getViewport().setBackground(CARD_BACKGROUND_DEEP);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        return scrollPane;
    }

    // Bingo tab

    private JPanel buildBingoCard(ParentsGuildPlugin.BingoPanelState bingo, ParentsGuildPlugin.BingoBoardState board)
    {
        final JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(CARD_BORDER),
            BorderFactory.createEmptyBorder(10, 14, 10, 10)
        ));
        card.setBackground(CARD_BACKGROUND);
        card.setAlignmentX(LEFT_ALIGNMENT);

        final JLabel titleLabel = new JLabel(board.gameLabel());
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 14F));
        titleLabel.setAlignmentX(LEFT_ALIGNMENT);
        boardButton.setAlignmentX(LEFT_ALIGNMENT);

        card.add(titleLabel);
        card.add(Box.createVerticalStrut(8));
        card.add(profileLine("Game", board.getBingoName()));
        card.add(profileLine("Team", board.getTeamName()));
        if (!board.getMetricBaselineWarning().isEmpty())
        {
            final JTextArea warning = wrappedTextArea(board.getMetricBaselineWarning());
            warning.setFont(warning.getFont().deriveFont(Font.BOLD));
            warning.setForeground(new Color(255, 210, 132));
            warning.setBackground(new Color(48, 32, 15));
            warning.setOpaque(true);
            warning.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(240, 179, 79), 2),
                BorderFactory.createEmptyBorder(6, 6, 6, 6)));
            ParentsGuildUi.fitWrappedText(warning, 240);
            card.add(Box.createVerticalStrut(6));
            card.add(warning);
        }
        if (!board.getTeamMembers().isEmpty())
        {
            card.add(profileLine("Members", String.join(", ", board.getTeamMembers())));
        }
        if (board.isChutesLadders())
        {
            final ParentsGuildPlugin.ChutesLaddersState race = board.getRace();
            card.add(profileLine("Status", race.displayStatus()));
            card.add(profileLine("Position", race.getPosition() > 0 ? "Square " + race.getPosition() : "Start"));
            for (ParentsGuildPlugin.BoardPiece piece : race.getPieces())
            {
                card.add(profileLine(piece.getTeamName(), piece.getFinishPlace() > 0
                    ? "Finished #" + piece.getFinishPlace() : piece.getPosition() > 0 ? "Square " + piece.getPosition() : "Start"));
            }
        }
        else if (bingo != null && bingo.isActive() && bingo.isMatched()
            && board.getBingoName().equals(bingo.getBingoName()) && board.getTeamName().equals(bingo.getTeamName()))
        {
            card.add(profileLine("Completed", ParentsGuildPlugin.formatMetricValue(bingo.getCompletedTiles())));
            card.add(profileLine("Pending", ParentsGuildPlugin.formatMetricValue(bingo.getPendingTiles())));
            card.add(profileLine("Remaining", ParentsGuildPlugin.formatMetricValue(bingo.getRemainingTiles())));
            if (!bingo.getRecentActivity().isEmpty())
            {
                card.add(Box.createVerticalStrut(8));
                card.add(sectionLabel("Recent Activity"));
                for (ParentsGuildPlugin.BingoActivityState activity : bingo.getRecentActivity())
                {
                    card.add(profileLine("-", activity.getLabel()));
                }
            }
        }
        card.add(Box.createVerticalStrut(8));
        final JPanel preview = board.isChutesLadders() ? null : buildBingoPreview(board);
        if (preview != null)
        {
            card.add(preview);
            card.add(Box.createVerticalStrut(8));
        }
        card.add(boardButton);
        card.add(Box.createVerticalStrut(6));
        final JPanel boardActions = new JPanel();
        boardActions.setLayout(new BoxLayout(boardActions, BoxLayout.Y_AXIS));
        boardActions.setOpaque(false);
        boardActions.setAlignmentX(LEFT_ALIGNMENT);
        final JButton websiteButton = linkButton("Open Website Board", plugin::openWebsiteBingoBoard);
        websiteButton.setMaximumSize(boardButton.getMaximumSize());
        boardActions.add(websiteButton);
        boardActions.add(Box.createVerticalStrut(6));
        updateWomButton.setAlignmentX(LEFT_ALIGNMENT);
        boardActions.add(updateWomButton);
        card.add(boardActions);
        return card;
    }

    private JPanel buildAnnouncementCard(ParentsGuildPlugin.AnnouncementState announcement, boolean unseen)
    {
        final JButton markSeenButton = unseen
            ? linkButton("Mark Seen", () -> {
                plugin.markAnnouncementSeen(currentAnnouncementMarker);
                announcementExpanded = false;
                profileSnapshot = null;
                if (latestState != null) updateState(latestState);
            })
            : null;
        final JPanel card = baseCard("Announcement", unseen ? GREEN_GLOW : new Color(84, 135, 74), unseen, markSeenButton);
        if (announcement == null || announcement.getMessage() == null || announcement.getMessage().trim().isEmpty())
        {
            card.add(profileLine("Status", "No announcement"));
        }
        else
        {
            final String message = announcement.getMessage();
            if (announcement.getUpdatedAtUtc() != null && !announcement.getUpdatedAtUtc().trim().isEmpty())
            {
                card.add(profileLine("Updated", formatDateTime(announcement.getUpdatedAtUtc())));
            }
            final JButton toggle = linkButton(announcementExpanded ? "Collapse" : "Expand", () -> {
                announcementExpanded = !announcementExpanded;
                if (latestState != null)
                {
                    profileSnapshot = null;
                    updateState(latestState);
                }
            });
            if (!unseen) card.add(toggle);
            if (announcementExpanded || unseen)
            {
                card.add(wrapLabel(message));
            }
            else
            {
                card.add(wrapLabel(message.length() > 120 ? message.substring(0, 117) + "..." : message));
            }
        }
        return card;
    }

    private JPanel buildQuickLinksCard(ParentsGuildPlugin.QuickLinksState links, ParentsGuildPlugin.ClanProfileState profile)
    {
        final JPanel card = baseCard("Quick Links", new Color(80, 123, 171), false);
        if (links == null)
        {
            card.add(profileLine("Status", "No links available"));
        }
        else
        {
            final JPanel grid = new JPanel(new GridLayout(0, 2, 6, 6));
            grid.setOpaque(false);
            grid.setAlignmentX(LEFT_ALIGNMENT);
            addLink(grid, "Website", plugin::openWebsiteHome);
            if (!ParentsGuildPlugin.discordInviteUrl(links.getDiscordInviteCode()).isEmpty())
            {
                addLink(grid, "Discord", () -> plugin.openDiscordInvite(links.getDiscordInviteCode()));
            }
            if (links.getWomGroupId() > 0)
            {
                addLink(grid, "WOM Group", () -> plugin.openWomGroup(links.getWomGroupId()));
            }
            if (profile != null && profile.isAvailable())
            {
                addLink(grid, "My Profile", () -> plugin.openWebsiteProfile(profile));
            }
            if (grid.getComponentCount() == 0)
            {
                card.add(profileLine("Status", "No links available"));
            }
            else
            {
                card.add(grid);
            }
        }
        return card;
    }

    private JPanel buildBingoPreview(ParentsGuildPlugin.BingoBoardState board)
    {
        if (board == null || !board.isVisible() || board.getGrid().isEmpty())
        {
            return null;
        }

        final int rows = Math.max(1, board.getRowsCount());
        final int cols = Math.max(1, board.getColsCount());
        final JPanel preview = new JPanel(new GridLayout(rows, cols, 3, 3));
        preview.setOpaque(false);
        preview.setAlignmentX(LEFT_ALIGNMENT);
        preview.setMaximumSize(new Dimension(Integer.MAX_VALUE, Math.min(150, rows * 22)));
        preview.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(CARD_BORDER),
            BorderFactory.createEmptyBorder(6, 6, 6, 6)
        ));

        for (int rowIndex = 0; rowIndex < rows; rowIndex++)
        {
            final List<ParentsGuildPlugin.BingoBoardCell> row = rowIndex < board.getGrid().size()
                ? board.getGrid().get(rowIndex)
                : java.util.Collections.emptyList();
            for (int colIndex = 0; colIndex < cols; colIndex++)
            {
                final ParentsGuildPlugin.BingoBoardCell cell = colIndex < row.size() ? row.get(colIndex) : null;
                preview.add(bingoPreviewSquare(cell));
            }
        }
        return preview;
    }

    private JPanel bingoPreviewSquare(ParentsGuildPlugin.BingoBoardCell cell)
    {
        final JPanel square = new JPanel();
        square.setPreferredSize(new Dimension(18, 18));
        square.setMinimumSize(new Dimension(12, 12));
        square.setOpaque(true);
        if (cell == null || "blank".equalsIgnoreCase(cell.getTileType()))
        {
            square.setBackground(CARD_BACKGROUND_DEEP);
            square.setBorder(BorderFactory.createLineBorder(CARD_BORDER));
        }
        else if (cell.isCompleted())
        {
            square.setBackground(new Color(56, 142, 72));
            square.setBorder(BorderFactory.createLineBorder(new Color(116, 222, 128)));
        }
        else if (cell.isPending())
        {
            square.setBackground(new Color(184, 137, 42));
            square.setBorder(BorderFactory.createLineBorder(new Color(245, 205, 94)));
        }
        else
        {
            square.setBackground(CARD_BACKGROUND_DEEP);
            square.setBorder(BorderFactory.createLineBorder(CARD_BORDER));
        }
        return square;
    }

    // Events tab

    private JPanel buildCompactEventTiming(ParentsGuildPlugin.UpcomingEventState event)
    {
        final Instant startsAt = parseEventInstant(event.getStartsAtUtc());
        if (startsAt == null)
        {
            return null;
        }
        Instant endsAt = parseEventInstant(event.getEndsAtUtc());
        if (endsAt == null || endsAt.isBefore(startsAt))
        {
            endsAt = startsAt.plus(2, ChronoUnit.HOURS);
        }
        final String status = eventStatusLabel(event);
        final CompactEventTimePanel panel = new CompactEventTimePanel(
            startsAt,
            endsAt,
            eventAccent(status),
            "Ongoing".equals(status),
            plugin.useDayFirstDates(),
            plugin.useTwentyFourHourTime()
        );
        panel.setAlignmentX(LEFT_ALIGNMENT);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 70));
        return panel;
    }

    private JPanel buildEventCard(ParentsGuildPlugin.UpcomingEventState event, ParentsGuildPlugin.CompetitionView matchingCompetition)
    {
        final String status = eventStatusLabel(event);
        final JPanel card = new JPanel()
        {
            @Override public Dimension getMaximumSize()
            {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(cardBorder(CARD_BORDER, false));
        card.setBackground(CARD_BACKGROUND);
        card.setAlignmentX(LEFT_ALIGNMENT);
        final String descriptionTypeLine = eventDescriptionTypeLine(event.getDescription());
        final JTextArea eventTitle = wrapHighlightLabel(event.getTitle());
        eventTitle.setFont(eventTitle.getFont().deriveFont(Font.BOLD, 16F));
        card.add(eventTitle);
        final JPanel statusRow = new JPanel(new ParentsGuildWrapLayout());
        statusRow.setOpaque(false);
        statusRow.setAlignmentX(LEFT_ALIGNMENT);
        final JLabel statusLabel = mutedLine(status);
        statusLabel.setForeground(eventAccent(status));
        statusRow.add(statusLabel);
        final String countdown = eventCountdown(parseEventInstant(event.getStartsAtUtc()), parseEventInstant(event.getEndsAtUtc()), Instant.now());
        if (!countdown.isEmpty())
        {
            final JTextArea countdownLabel = wrapMutedLine(countdown);
            countdownLabel.setFont(countdownLabel.getFont().deriveFont(11F));
            statusRow.add(countdownLabel);
        }
        card.add(statusRow);
        if (!descriptionTypeLine.isEmpty())
        {
            card.add(mutedLine(descriptionTypeLine));
        }
        else if (event.getType() != null && !event.getType().trim().isEmpty())
        {
            card.add(mutedLine(event.getType()));
        }
        final JPanel eventTiming = buildCompactEventTiming(event);
        if (eventTiming != null)
        {
            card.add(eventTiming);
            card.add(Box.createVerticalStrut(4));
        }
        if (event.getLocation() != null && !event.getLocation().trim().isEmpty())
        {
            card.add(wrapMutedLine("Location: " + event.getLocation()));
        }
        if (event.getInterestedCount() > 0)
        {
            card.add(mutedLine("Interested: " + ParentsGuildPlugin.formatMetricValue(event.getInterestedCount())));
        }
        if (matchingCompetition != null)
        {
            card.add(Box.createVerticalStrut(6));
            addCompetitionLeaderboard(card, matchingCompetition);
        }
        if (matchingCompetition != null)
        {
            card.add(Box.createVerticalStrut(6));
            card.add(linkButton("Open WOM Event", () -> plugin.openWomCompetition(matchingCompetition.getId())));
        }
        else if (event.getWomCompetitionId() > 0)
        {
            card.add(Box.createVerticalStrut(6));
            card.add(linkButton("Open WOM Event", () -> plugin.openWomCompetition(event.getWomCompetitionId())));
        }
        return card;
    }

    static String eventCountdown(Instant start, Instant end, Instant now)
    {
        if (start == null) return end == null ? "" : now.isBefore(end) ? "Ends in " + countdownDuration(now, end) : "Ended";
        if (now.isBefore(start)) return "Starts in " + countdownDuration(now, start);
        if (end == null) return "In progress";
        return now.isBefore(end) ? "Ends in " + countdownDuration(now, end) : "Ended";
    }

    private static String countdownDuration(Instant now, Instant target)
    {
        long minutes = Math.max(0, ChronoUnit.MINUTES.between(now, target));
        if (minutes < 1) return "<1m";
        long days = minutes / 1440;
        long hours = (minutes % 1440) / 60;
        long remainder = minutes % 60;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + remainder + "m";
        return minutes + "m";
    }

    // Shared UI helpers

    private JPanel baseCard(String title)
    {
        return baseCard(title, CARD_BORDER, false);
    }

    private JPanel baseCard(String title, Color accent, boolean glow)
    {
        return baseCard(title, accent, glow, null);
    }

    private JPanel baseCard(String title, Color accent, boolean glow, JButton actionButton)
    {
        final JPanel card = new JPanel()
        {
            @Override public Dimension getMaximumSize()
            {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(cardBorder(CARD_BORDER, glow));
        card.setBackground(CARD_BACKGROUND);
        card.setAlignmentX(LEFT_ALIGNMENT);

        final JPanel header = new JPanel(new ParentsGuildWrapLayout())
        {
            @Override public Dimension getMaximumSize()
            {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        header.setOpaque(false);
        header.setAlignmentX(LEFT_ALIGNMENT);

        final JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 14F));
        titleLabel.setForeground(glow ? GREEN_GLOW : HIGHLIGHT);
        titleLabel.setAlignmentX(LEFT_ALIGNMENT);
        header.add(titleLabel);
        if (actionButton != null)
        {
            header.add(actionButton);
        }
        if (!title.isEmpty())
        {
            card.add(header);
            card.add(Box.createVerticalStrut(8));
        }
        return card;
    }

    private static javax.swing.border.Border cardBorder(Color accent, boolean glow)
    {
        final javax.swing.border.Border inner = BorderFactory.createEmptyBorder(10, 14, 10, 10);
        if (!glow)
        {
            return BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(accent), inner);
        }
        return BorderFactory.createCompoundBorder(
            BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(GREEN_GLOW, 2),
                BorderFactory.createLineBorder(new Color(36, 92, 45), 1)
            ),
            inner
        );
    }

    private JLabel sectionLabel(String text)
    {
        final JLabel label = new JLabel(text);
        label.setForeground(HIGHLIGHT);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 13F));
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    private JTextArea wrapHighlightLabel(String text)
    {
        final JTextArea label = wrappedTextArea(text);
        label.setForeground(HIGHLIGHT);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 13F));
        return label;
    }

    private JLabel mutedLine(String text)
    {
        final JLabel label = new JLabel(text == null || text.trim().isEmpty() ? "-" : text);
        label.setForeground(MUTED);
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    private JTextArea wrapMutedLine(String text)
    {
        final JTextArea area = wrappedTextArea(text);
        area.setForeground(MUTED);
        return area;
    }

    private JTextArea wrapLabel(String text)
    {
        return wrappedTextArea(text);
    }

    private JTextArea wrapProfileLine(String label, String value)
    {
        return wrappedTextArea(label + ": " + (value == null || value.trim().isEmpty() ? "-" : value));
    }

    private JTextArea wrappedTextArea(String text)
    {
        final JTextArea area = new JTextArea(text == null ? "" : text);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(new JLabel().getFont());
        area.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        area.setAlignmentX(LEFT_ALIGNMENT);
        area.setForeground(ParentsGuildUi.TEXT);
        ParentsGuildUi.watchWrappedTextWidth(area);
        area.setPreferredSize(null);
        return area;
    }

    private JButton linkButton(String label, Runnable action)
    {
        final JButton button = new JButton(label);
        ParentsGuildUi.styleButton(button, false);
        button.setAlignmentX(LEFT_ALIGNMENT);
        button.addActionListener(event -> {
            if (action != null)
            {
                action.run();
            }
        });
        return button;
    }

    private JButton iconButton(String label, String tooltip, Runnable action)
    {
        final JButton button = new JButton(label);
        ParentsGuildUi.styleButton(button, false);
        button.setToolTipText(tooltip);
        button.getAccessibleContext().setAccessibleName(tooltip);
        button.setAlignmentX(LEFT_ALIGNMENT);
        button.setPreferredSize(new Dimension(34, 30));
        button.setMaximumSize(new Dimension(34, 30));
        button.addActionListener(event -> {
            if (action != null)
            {
                action.run();
            }
        });
        return button;
    }

    private void addLink(JPanel container, String label, Runnable action)
    {
        final JButton button = linkButton(label, action);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        container.add(button);
    }

    // Event text and matching helpers

    private static String eventDescriptionTypeLine(String description)
    {
        for (String line : normalizedEventDescription(description).split("\n"))
        {
            final String trimmed = line.trim();
            if (trimmed.toLowerCase(Locale.ROOT).startsWith("type:"))
            {
                return trimmed;
            }
        }
        return "";
    }

    private static String normalizedEventDescription(String description)
    {
        return (description == null ? "" : description)
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replaceAll("(?i)\\s+(Type\\s*:)", "\n$1")
            .replaceAll("(?i)\\s+(Wise\\s+Old\\s+Man\\s*:)", "\n$1");
    }

    private JPanel buildEmptyState(boolean loading)
    {
        final JPanel panel = new JPanel(new BorderLayout())
        {
            @Override public Dimension getMaximumSize()
            {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(CARD_BORDER),
            BorderFactory.createEmptyBorder(12, 12, 12, 12)
        ));
        panel.setBackground(CARD_BACKGROUND);

        final JTextArea label = wrappedTextArea(loading ? "Loading events..." : "No upcoming events or active competitions. Check back later or request to host an event.");
        panel.add(label, BorderLayout.CENTER);
        panel.setAlignmentX(LEFT_ALIGNMENT);
        return panel;
    }

    // Profile tab

    private JPanel buildClanProfileCard(ParentsGuildPlugin.ClanProfileState profile)
    {
        final JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(CARD_BORDER),
            BorderFactory.createEmptyBorder(10, 14, 10, 10)
        ));
        card.setBackground(CARD_BACKGROUND);
        card.setAlignmentX(LEFT_ALIGNMENT);

        final JLabel titleLabel = new JLabel("Clan Profile");
        titleLabel.setForeground(HIGHLIGHT);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 14F));
        titleLabel.setAlignmentX(LEFT_ALIGNMENT);
        card.add(titleLabel);
        card.add(Box.createVerticalStrut(6));
        if (!plugin.isAttendancePairingConfigured())
        {
            card.add(wrapMutedLine("Pairing: Discord authorization for attendance. Attendance records locally visible active roster members only."));
            card.add(Box.createVerticalStrut(6));
        }

        if (profile == null || !profile.isAvailable())
        {
            final JTextArea unavailableLabel = wrapLabel(profile == null ? "Clan profile unavailable." : profile.getMessage());
            unavailableLabel.setAlignmentX(LEFT_ALIGNMENT);
            card.add(unavailableLabel);
            return card;
        }

        card.add(profileRankLine("Clan rank", profile.getDisplayRank(), true));
        final JLabel points = profileLine("Points", ParentsGuildPlugin.formatMetricValue(profile.getCombinedPoints()));
        points.setFont(points.getFont().deriveFont(Font.BOLD, 18F));
        points.setForeground(ParentsGuildUi.TEXT);
        card.add(points);
        card.add(Box.createVerticalStrut(6));
        card.add(profileRankLine("Points tier", profile.getComputedRank(), false));
        card.add(profileRankLine("Next points tier", profile.getNextRank(), false));
        card.add(profileLine("Points to next tier", ParentsGuildPlugin.formatMetricValue(profile.getPointsUntilNextRank())));

        return card;
    }

    private JPanel profileRankLine(String label, String rank, boolean emphasized)
    {
        final JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        row.setAlignmentX(LEFT_ALIGNMENT);
        final JLabel prefix = new JLabel(label + ": ");
        final JLabel name = new JLabel(rank == null || rank.trim().isEmpty() ? "-" : rank);
        name.putClientProperty("html.disable", Boolean.TRUE);
        name.setIconTextGap(4);
        for (JLabel part : new JLabel[]{prefix, name})
        {
            part.setForeground(emphasized ? HIGHLIGHT : ParentsGuildUi.TEXT);
            if (emphasized) part.setFont(part.getFont().deriveFont(Font.BOLD, 15F));
            row.add(part);
        }
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, Math.max(20, row.getPreferredSize().height)));
        plugin.loadProfileRankIcon(rank, image -> {
            if (image == null) return;
            final double scale = Math.min(16D / image.getWidth(), 16D / image.getHeight());
            name.setIcon(new ImageIcon(image.getScaledInstance(Math.max(1, (int) Math.round(image.getWidth() * scale)),
                Math.max(1, (int) Math.round(image.getHeight() * scale)), Image.SCALE_SMOOTH)));
            row.revalidate();
            row.repaint();
        });
        return row;
    }

    private static JLabel profileLine(String label, String value)
    {
        final JLabel line = new JLabel(label + ": " + (value == null || value.trim().isEmpty() ? "-" : value));
        line.setForeground(ParentsGuildUi.TEXT);
        line.setAlignmentX(LEFT_ALIGNMENT);
        return line;
    }

    // WOM leaderboard cards

    private JPanel buildCompetitionCard(ParentsGuildPlugin.CompetitionView competition)
    {
        final JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(CARD_BORDER),
            BorderFactory.createEmptyBorder(10, 14, 10, 10)
        ));
        card.setBackground(CARD_BACKGROUND);
        card.setAlignmentX(LEFT_ALIGNMENT);

        final JTextArea titleLabel = wrapHighlightLabel(competition.getTitle());
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 14F));
        titleLabel.setAlignmentX(LEFT_ALIGNMENT);

        final JTextArea metricLabel = wrapMutedLine(metricText(competition));
        metricLabel.setAlignmentX(LEFT_ALIGNMENT);

        final JPanel leaderboard = createLeaderboardPanel(competition.getLeaderboardEntries(), competition.getMetric());

        card.add(titleLabel);
        card.add(Box.createVerticalStrut(4));
        card.add(wrapMutedLine(eventCountdown(competition.getStartsAt(), competition.getEndsAt(), Instant.now())));
        card.add(Box.createVerticalStrut(4));
        card.add(metricLabel);
        card.add(Box.createVerticalStrut(10));
        card.add(sectionLabel("Leaderboard"));
        card.add(Box.createVerticalStrut(4));
        card.add(leaderboard);

        if (competition.getLocalPlayerEntry() != null)
        {
            final JLabel youLabel = new JLabel("Event rank: #" + competition.getLocalPlayerEntry().getRank());
            youLabel.setForeground(HIGHLIGHT);
            youLabel.setAlignmentX(LEFT_ALIGNMENT);
            card.add(Box.createVerticalStrut(8));
            card.add(youLabel);
            card.add(profileLine("Gained", ParentsGuildPlugin.formatWomLeaderboardValue(competition.getMetric(), competition.getLocalPlayerEntry().getGained())));
            card.add(profileLine("Gap to next", ParentsGuildPlugin.formatWomLeaderboardValue(competition.getMetric(), competition.getGapToNext())));
        }
        card.add(Box.createVerticalStrut(6));
        card.add(linkButton("Open WOM Event", () -> plugin.openWomCompetition(competition.getId())));

        return card;
    }

    private void addCompetitionLeaderboard(JPanel card, ParentsGuildPlugin.CompetitionView competition)
    {
        final JTextArea metricLabel = wrapMutedLine(metricText(competition));
        metricLabel.setAlignmentX(LEFT_ALIGNMENT);

        final JPanel leaderboard = createLeaderboardPanel(competition.getLeaderboardEntries(), competition.getMetric());

        card.add(Box.createVerticalStrut(10));
        card.add(sectionLabel("WOM Leaderboard"));
        card.add(metricLabel);
        card.add(Box.createVerticalStrut(6));
        card.add(leaderboard);

        if (competition.getLocalPlayerEntry() != null)
        {
            final JLabel youLabel = new JLabel("Event rank: #" + competition.getLocalPlayerEntry().getRank());
            youLabel.setForeground(HIGHLIGHT);
            youLabel.setAlignmentX(LEFT_ALIGNMENT);
            card.add(Box.createVerticalStrut(8));
            card.add(youLabel);
            card.add(profileLine("Gained", ParentsGuildPlugin.formatWomLeaderboardValue(competition.getMetric(), competition.getLocalPlayerEntry().getGained())));
            card.add(profileLine("Gap to next", ParentsGuildPlugin.formatWomLeaderboardValue(competition.getMetric(), competition.getGapToNext())));
        }
    }

    private static Consumer<String> onEdt(Consumer<String> callback)
    {
        return message -> {
            if (SwingUtilities.isEventDispatchThread())
            {
                callback.accept(message);
            }
            else
            {
                SwingUtilities.invokeLater(() -> callback.accept(message));
            }
        };
    }

    private static ParentsGuildPlugin.CompetitionView findMatchingCompetition(
        ParentsGuildPlugin.UpcomingEventState event,
        List<ParentsGuildPlugin.CompetitionView> competitions
    )
    {
        final int competitionId = event.getWomCompetitionId();
        if (competitionId > 0)
        {
            for (ParentsGuildPlugin.CompetitionView competition : competitions)
            {
                if (competition.getId() == competitionId)
                {
                    return competition;
                }
            }
            return null;
        }

        final String eventTitle = normalizeMatchText(event.getTitle());
        final String eventType = normalizeMatchText(event.getType() + " " + event.getDescription());
        for (ParentsGuildPlugin.CompetitionView competition : competitions)
        {
            if (!eventOverlapsCompetition(event, competition))
            {
                continue;
            }
            final String competitionTitle = normalizeMatchText(competition.getTitle());
            if (!eventTitle.isEmpty() && !competitionTitle.isEmpty()
                && (eventTitle.contains(competitionTitle) || competitionTitle.contains(eventTitle)))
            {
                return competition;
            }
            if ((eventTitle + eventType).contains("sotw") && competitionTitle.contains("sotw")
                || (eventTitle + eventType).contains("botw") && competitionTitle.contains("botw"))
            {
                return competition;
            }
        }
        return null;
    }

    private static boolean eventOverlapsCompetition(ParentsGuildPlugin.UpcomingEventState event, ParentsGuildPlugin.CompetitionView competition)
    {
        final Instant eventStart = parseEventInstant(event.getStartsAtUtc());
        final Instant eventEnd = parseEventInstant(event.getEndsAtUtc());
        if (eventStart == null || eventEnd == null)
        {
            return false;
        }
        return !eventStart.isAfter(competition.getEndsAt()) && !eventEnd.isBefore(competition.getStartsAt());
    }

    private static String eventStatusLabel(ParentsGuildPlugin.UpcomingEventState event)
    {
        final Instant now = Instant.now();
        final Instant startsAt = parseEventInstant(event.getStartsAtUtc());
        final Instant endsAt = parseEventInstant(event.getEndsAtUtc());
        if (startsAt != null && !now.isBefore(startsAt) && (endsAt == null || now.isBefore(endsAt)))
        {
            return "Ongoing";
        }
        if (startsAt != null && now.isBefore(startsAt) && isWeeklyEvent(event))
        {
            return "Weekly event";
        }
        return "Upcoming";
    }

    private static boolean isWeeklyEvent(ParentsGuildPlugin.UpcomingEventState event)
    {
        return event.isRecurring() && event.getRecurrenceFrequency() == 2;
    }

    static Instant parseEventInstant(String value)
    {
        if (value == null || value.trim().isEmpty())
        {
            return null;
        }
        try
        {
            return Instant.parse(value.trim());
        }
        catch (RuntimeException ignored)
        {
            try
            {
                return OffsetDateTime.parse(value.trim()).toInstant();
            }
            catch (RuntimeException ignoredAgain)
            {
                return null;
            }
        }
    }

    private String formatDateTime(String value)
    {
        final Instant instant = parseEventInstant(value);
        return instant == null
            ? (value == null || value.trim().isEmpty() ? "-" : value)
            : ParentsGuildDateTimeFormatter.formatDateTime(instant, plugin.useDayFirstDates(), plugin.useTwentyFourHourTime());
    }

    private static Color eventAccent(String status)
    {
        if ("Ongoing".equals(status))
        {
            return new Color(84, 190, 103);
        }
        if ("Weekly event".equals(status))
        {
            return new Color(104, 145, 190);
        }
        return HIGHLIGHT;
    }

    private static String normalizeMatchText(String value)
    {
        return (value == null ? "" : value)
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "");
    }

    private static String announcementMarker(ParentsGuildPlugin.AnnouncementState announcement)
    {
        if (announcement == null || announcement.getMessage() == null || announcement.getMessage().trim().isEmpty())
        {
            return "";
        }
        final String updatedAt = announcement.getUpdatedAtUtc() == null ? "" : announcement.getUpdatedAtUtc().trim();
        return updatedAt.isEmpty() ? announcement.getMessage().trim() : updatedAt;
    }

    private static String metricText(ParentsGuildPlugin.CompetitionView competition)
    {
        final String metric = competition.getMetric() == null || competition.getMetric().trim().isEmpty()
            ? "metric unavailable"
            : competition.getMetric();
        return metric;
    }

    private JPanel createLeaderboardPanel(List<ParentsGuildPlugin.LeaderboardEntry> entries, String metric)
    {
        final JPanel leaderboard = new JPanel()
        {
            @Override public Dimension getMaximumSize()
            {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }
        };
        leaderboard.setLayout(new BoxLayout(leaderboard, BoxLayout.Y_AXIS));
        leaderboard.setOpaque(false);
        leaderboard.setAlignmentX(LEFT_ALIGNMENT);

        if (entries.isEmpty())
        {
            final JTextArea emptyLabel = wrapMutedLine("No participant data available.");
            emptyLabel.setAlignmentX(LEFT_ALIGNMENT);
            leaderboard.add(emptyLabel);
        }

        final Font rankFont = new Font(Font.MONOSPACED, Font.PLAIN, 11);
        int rankWidth = 0;
        for (ParentsGuildPlugin.LeaderboardEntry entry : entries)
        {
            rankWidth = Math.max(rankWidth, leaderboard.getFontMetrics(rankFont).stringWidth("#" + entry.getRank()));
        }
        rankWidth += 4;
        for (ParentsGuildPlugin.LeaderboardEntry entry : entries)
        {
            final String label = entry.getDisplayName();
            final JLabel rank = new JLabel("#" + entry.getRank());
            rank.setFont(rankFont);
            rank.setForeground(MUTED);
            rank.setVerticalAlignment(SwingConstants.TOP);
            rank.setPreferredSize(new Dimension(rankWidth, rank.getPreferredSize().height));
            final JTextArea identity = wrapLabel(label);
            identity.setFont(rankFont);
            if (entry.isLocalPlayer())
            {
                identity.setForeground(HIGHLIGHT);
                identity.setToolTipText("Your account");
            }

            final JLabel gained = new JLabel("+" + ParentsGuildPlugin.formatWomLeaderboardValue(metric, entry.getGained()), SwingConstants.RIGHT);
            gained.setFont(rankFont);
            gained.setForeground(ParentsGuildUi.TEXT);
            gained.setVerticalAlignment(SwingConstants.TOP);
            gained.setToolTipText("Full value: +" + ParentsGuildPlugin.formatMetricValue(entry.getGained()));

            final JPanel row = new JPanel(new BorderLayout(4, 0))
            {
                @Override public Dimension getMaximumSize()
                {
                    return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
                }
            };
            row.setOpaque(false);
            row.setAlignmentX(LEFT_ALIGNMENT);
            row.add(rank, BorderLayout.WEST);
            row.add(identity, BorderLayout.CENTER);
            row.add(gained, BorderLayout.EAST);
            leaderboard.add(row);
        }

        return leaderboard;
    }

    // Nested scroll and timeline components

    @Override
    public void scrollRectToVisible(Rectangle contentRect)
    {
        contentRect.x = 0;
        super.scrollRectToVisible(contentRect);
    }

    private static final class CompactEventTimePanel extends JPanel
    {
        private static final int VISIBLE_DAYS = 7;
        private final Instant startsAt;
        private final Instant endsAt;
        private final Color color;
        private final boolean ongoing;
        private final boolean dayFirstDates;
        private final boolean twentyFourHourTime;
        private final ZonedDateTime visibleStart;
        private final ZonedDateTime visibleEnd;

        CompactEventTimePanel(Instant startsAt, Instant endsAt, Color color, boolean ongoing, boolean dayFirstDates, boolean twentyFourHourTime)
        {
            this.startsAt = startsAt;
            this.endsAt = endsAt;
            this.color = color == null ? HIGHLIGHT : color;
            this.ongoing = ongoing;
            this.dayFirstDates = dayFirstDates;
            this.twentyFourHourTime = twentyFourHourTime;
            this.visibleStart = LocalDate.now(LOCAL_ZONE).atStartOfDay(LOCAL_ZONE);
            this.visibleEnd = visibleStart.plusDays(VISIBLE_DAYS);
            setPreferredSize(new Dimension(185, 70));
            setMinimumSize(new Dimension(150, 70));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 70));
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics)
        {
            super.paintComponent(graphics);
            final Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            final int width = getWidth();
            final int left = 0;
            final int right = Math.max(left + 1, width - 1);
            final int barY = 56;

            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            g.setColor(MUTED);
            g.drawString("Start " + ParentsGuildDateTimeFormatter.formatDateTime(startsAt, dayFirstDates, twentyFourHourTime), left, 14);
            g.drawString("End " + ParentsGuildDateTimeFormatter.formatDateTime(endsAt, dayFirstDates, twentyFourHourTime), left, 29);

            final Font dayFont = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
            g.setFont(dayFont);
            final FontMetrics dayMetrics = g.getFontMetrics(dayFont);
            final String nowLabel = "Now";
            final Font nowFont = new Font(Font.SANS_SERIF, Font.BOLD, 11);
            final FontMetrics nowMetrics = g.getFontMetrics(nowFont);
            final int nowX = ongoing ? xForInstant(Instant.now(), left, right) : Integer.MIN_VALUE;
            final int nowLabelX = ongoing
                ? clamp(nowX - nowMetrics.stringWidth(nowLabel) / 2, left, right - nowMetrics.stringWidth(nowLabel))
                : Integer.MIN_VALUE;
            int previousLabelRight = Integer.MIN_VALUE;
            for (int day = 0; day <= VISIBLE_DAYS; day++)
            {
                final int x = xForInstant(visibleStart.plusDays(day).toInstant(), left, right);
                g.setColor(new Color(65, 65, 65));
                g.drawLine(x, 41, x, 64);
                if (day < VISIBLE_DAYS)
                {
                    final String label = ParentsGuildDateTimeFormatter.calendarDayFormatter(dayFirstDates)
                        .format(visibleStart.plusDays(day));
                    final int labelWidth = dayMetrics.stringWidth(label);
                    final int labelX = clamp(x - labelWidth / 2, left, right - labelWidth);
                    final int labelRight = labelX + labelWidth;
                    final boolean collidesWithPrevious = labelX < previousLabelRight + 4;
                    final boolean collidesWithNow = ongoing
                        && labelX < nowLabelX + nowMetrics.stringWidth(nowLabel) + 4
                        && labelRight + 4 > nowLabelX;
                    if (!collidesWithPrevious && !collidesWithNow)
                    {
                        g.setColor(MUTED);
                        g.drawString(label, labelX, 47);
                        previousLabelRight = labelRight;
                    }
                }
            }

            g.setStroke(new BasicStroke(5F, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(58, 58, 58));
            g.drawLine(left, barY, right, barY);
            g.setColor(color);
            final Instant now = Instant.now();
            final Instant displayStart = ongoing && now.isAfter(startsAt) ? now : startsAt;
            final int x1 = xForInstant(displayStart, left, right);
            final int x2 = Math.max(x1 + 4, xForInstant(endsAt, left, right));
            if (x2 >= left && x1 <= right)
            {
                g.drawLine(Math.max(left, x1), barY, Math.min(right, x2), barY);
            }
            if (ongoing)
            {
                final int currentX = xForInstant(now, left, right);
                g.setStroke(new BasicStroke(1F));
                g.setColor(new Color(236, 222, 174));
                g.drawLine(currentX, 50, currentX, 64);
                g.setFont(nowFont);
                g.drawString(nowLabel, nowLabelX, 53);
            }
            g.dispose();
        }

        private static int clamp(int value, int minimum, int maximum)
        {
            return Math.max(minimum, Math.min(value, Math.max(minimum, maximum)));
        }

        private int xForInstant(Instant instant, int left, int right)
        {
            final long rangeMillis = Math.max(1L, ChronoUnit.MILLIS.between(visibleStart, visibleEnd));
            final long offsetMillis = Math.max(0L, Math.min(rangeMillis, ChronoUnit.MILLIS.between(visibleStart, ZonedDateTime.ofInstant(instant, LOCAL_ZONE))));
            return left + Math.round((right - left) * (offsetMillis / (float) rangeMillis));
        }
    }

    private static final class FullWidthPanel extends JPanel implements Scrollable
    {
        @Override
        public Dimension getPreferredScrollableViewportSize()
        {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction)
        {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction)
        {
            return Math.max(16, visibleRect.height - 16);
        }

        @Override
        public boolean getScrollableTracksViewportWidth()
        {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight()
        {
            return false;
        }
    }
}
