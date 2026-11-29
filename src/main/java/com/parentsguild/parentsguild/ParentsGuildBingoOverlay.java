package com.parentsguild.parentsguild;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

class ParentsGuildBingoOverlay extends Overlay
{
    private static final Color BINGO_NAME_COLOR = new Color(86, 214, 108);
    private static final Color TEAM_NAME_COLOR = new Color(245, 196, 92);
    private static final Color DETAILS_COLOR = Color.WHITE;
    private static final Color SHADOW_COLOR = new Color(0, 0, 0, 180);
    private final ParentsGuildPlugin plugin;

    @Inject
    ParentsGuildBingoOverlay(ParentsGuildPlugin plugin)
    {
        this.plugin = plugin;
        setPosition(OverlayPosition.TOP_LEFT);
        setLayer(OverlayLayer.ALWAYS_ON_TOP);
        setResizable(true);
        setMinimumSize(80);
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        final ParentsGuildPlugin.BingoOverlayState state = plugin.getBingoOverlayState();
        if (state == null || !state.isVisible() || !plugin.showGameOverlay())
        {
            return null;
        }

        final Font originalFont = graphics.getFont();
        final Font overlayFont = originalFont.deriveFont(Font.BOLD, plugin.bingoOverlayFontSize());
        graphics.setFont(overlayFont);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        final String bingoNameText = state.getBingoName() + ":";
        final String teamNameText = state.getTeamName() + ":";
        final String timeText = ParentsGuildDateTimeFormatter.formatDateTime(
            Instant.now(),
            plugin.useDayFirstDates(),
            plugin.useTwentyFourHourTime()
        );
        final boolean background = plugin.gameOverlayBackground();
        final int padding = background ? 6 : 2;
        final int configuredWidth = getBounds().width;
        final int contentWidth = configuredWidth > 0 ? Math.max(1, configuredWidth - padding * 2) : 0;
        final List<String> bingoLines = new ArrayList<>();
        final List<String> teamLines = new ArrayList<>();
        wrapText(bingoLines, graphics.getFontMetrics(), bingoNameText, contentWidth);
        wrapText(teamLines, graphics.getFontMetrics(), teamNameText, contentWidth);
        graphics.setFont(originalFont.deriveFont(Font.PLAIN, Math.max(9f, plugin.bingoOverlayFontSize() - 3f)));
        final FontMetrics clockMetrics = graphics.getFontMetrics();
        final List<String> clockLines = new ArrayList<>();
        wrapText(clockLines, clockMetrics, timeText, contentWidth);
        graphics.setFont(overlayFont);
        final FontMetrics metrics = graphics.getFontMetrics();
        final List<List<String>> taskLines = new ArrayList<>();
        for (ParentsGuildPlugin.OverlayTask task : state.getTasks())
        {
            final String status = task.getStatus().replace('_', ' ');
            final String progress = task.getProgressText();
            final String heading = task.getLabel() + (status.isEmpty() ? "" : " [" + status + "]")
                + (progress.isEmpty() || task.getRequirements().size() > 1 ? "" : ": " + progress);
            final List<String> lines = new ArrayList<>();
            wrapText(lines, metrics, heading, contentWidth);
            for (String requirement : task.getRequirements()) wrapText(lines, metrics, requirement, contentWidth);
            taskLines.add(lines);
        }
        if (background)
        {
            int measuredWidth = 0;
            int measuredHeight = padding + metrics.getAscent()
                + (bingoLines.size() + teamLines.size()) * metrics.getHeight()
                + clockLines.size() * clockMetrics.getHeight() + 3 + metrics.getDescent() + padding;
            for (String line : bingoLines) measuredWidth = Math.max(measuredWidth, metrics.stringWidth(line));
            for (String line : teamLines) measuredWidth = Math.max(measuredWidth, metrics.stringWidth(line));
            for (String line : clockLines) measuredWidth = Math.max(measuredWidth, clockMetrics.stringWidth(line));
            for (List<String> lines : taskLines)
            {
                measuredHeight += 2 + lines.size() * metrics.getHeight();
                for (String line : lines) measuredWidth = Math.max(measuredWidth, metrics.stringWidth(line));
            }
            final int measuredBoundsWidth = configuredWidth > 0 ? configuredWidth : measuredWidth + padding * 2;
            final Graphics2D backdrop = (Graphics2D) graphics.create();
            backdrop.setColor(ParentsGuildUi.OVERLAY_BACKGROUND);
            backdrop.fillRoundRect(0, 0, measuredBoundsWidth, measuredHeight, 8, 8);
            backdrop.setColor(ParentsGuildUi.OVERLAY_BORDER);
            backdrop.drawRoundRect(0, 0, measuredBoundsWidth - 1, measuredHeight - 1, 8, 8);
            backdrop.dispose();
        }
        int y = padding + metrics.getAscent();
        int widestLine = 0;
        for (String line : bingoLines)
        {
            drawShadowedText(graphics, line, padding, y, BINGO_NAME_COLOR);
            widestLine = Math.max(widestLine, metrics.stringWidth(line));
            y += metrics.getHeight();
        }
        for (String line : teamLines)
        {
            drawShadowedText(graphics, line, padding, y, TEAM_NAME_COLOR);
            widestLine = Math.max(widestLine, metrics.stringWidth(line));
            y += metrics.getHeight();
        }
        graphics.setFont(originalFont.deriveFont(Font.PLAIN, Math.max(9f, plugin.bingoOverlayFontSize() - 3f)));
        final FontMetrics smallMetrics = graphics.getFontMetrics();
        for (String line : clockLines)
        {
            drawShadowedText(graphics, line, padding, y, DETAILS_COLOR);
            widestLine = Math.max(widestLine, smallMetrics.stringWidth(line));
            y += smallMetrics.getHeight();
        }
        graphics.setFont(overlayFont);
        y += 3;
        for (List<String> lines : taskLines)
        {
            y += 2;
            for (String line : lines)
            {
                y += metrics.getHeight();
                drawShadowedText(graphics, line, padding, y, DETAILS_COLOR);
                widestLine = Math.max(widestLine, metrics.stringWidth(line));
            }
        }
        final int height = y + metrics.getDescent() + padding;
        final int width = configuredWidth > 0 ? configuredWidth : widestLine + (padding * 2);
        graphics.setFont(originalFont);
        return new Dimension(width, height);
    }

    private static void wrapText(List<String> lines, FontMetrics metrics, String text, int width)
    {
        String remaining = text.trim();
        while (!remaining.isEmpty())
        {
            int end = remaining.length();
            if (width > 0 && metrics.stringWidth(remaining) > width)
            {
                end = 1;
                while (end < remaining.length() && metrics.stringWidth(remaining.substring(0, end + 1)) <= width)
                {
                    end++;
                }
                final int split = remaining.lastIndexOf(' ', end);
                if (split > 0 && metrics.stringWidth(remaining.substring(0, split)) <= width)
                {
                    end = split;
                }
            }
            lines.add(remaining.substring(0, end));
            remaining = remaining.substring(end).trim();
        }
    }

    private static void drawShadowedText(Graphics2D graphics, String text, int x, int y, Color color)
    {
        graphics.setColor(SHADOW_COLOR);
        graphics.drawString(text, x + 1, y + 1);
        graphics.setColor(color);
        graphics.drawString(text, x, y);
    }
}
