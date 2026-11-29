package com.parentsguild.parentsguild;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

@ConfigGroup("parentsguild")
public interface ParentsGuildConfig extends Config
{
    @ConfigSection(
        name = "Clan Games",
        description = "Bingo drop submission and overlay settings. Bingo and Snakes & Ladders metric progress is sent on the next sync.",
        position = 1
    )
    String bingoSection = "bingo";

    @ConfigSection(
        name = "Competitions",
        description = "Wise Old Man event tracking and leaderboard settings.",
        position = 2
    )
    String womSection = "wom";

    @ConfigSection(
        name = "Lifetime Loot",
        description = "Opt-in clan-wide loot record submissions. Lifetime Loot is queued and sent in batches, normally within five minutes; game-related drops are recorded separately.",
        position = 3
    )
    String lifetimeLootSection = "lifetimeLoot";

    @ConfigSection(
        name = "Display",
        description = "Date and time display preferences.",
        position = 4
    )
    String displaySection = "display";

    @ConfigSection(name = "Connection", description = "Website connection and account settings.", position = 0)
    String connectionSection = "connection";

    @ConfigSection(name = "Advanced", description = "Diagnostics and advanced options.", position = 6)
    String advancedSection = "advanced";

    @ConfigSection(
        name = "Privacy",
        description = "Live location only transmits while you are in the clan chat, Private Chat is On or Friends, and you are outside the Wilderness.",
        position = 5
    )
    String privacySection = "privacy";

    @ConfigItem(
        keyName = "websiteBaseUrl",
        name = "Website base URL",
        description = "The clan website URL",
        section = connectionSection,
        position = 0
    )
    default String websiteBaseUrl()
    {
        return "";
    }

    @ConfigItem(
        keyName = "enableBingoDrops",
        name = "Enable bingo drops",
        description = "Capture loot drops and submit them to the ParentsGuild bingo drop endpoint.",
        section = bingoSection,
        position = 0
    )
    default boolean enableBingoDrops()
    {
        return true;
    }

    @ConfigItem(
        keyName = "showBingoOverlay",
        name = "Show game overlay",
        description = "Display the assigned game, team, event time, and current tasks in a RuneLite overlay.",
        section = bingoSection,
        position = 1
    )
    default boolean showBingoOverlay()
    {
        return true;
    }

    @Range(min = 10, max = 32)
    @ConfigItem(
        keyName = "bingoOverlayFontSize",
        name = "Game overlay font size",
        description = "Font size for the on-screen game label.",
        section = bingoSection,
        position = 2
    )
    default int bingoOverlayFontSize()
    {
        return 16;
    }

    @ConfigItem(
        keyName = "gameOverlayBackground",
        name = "Game overlay background",
        description = "Add a subtle dark background behind the game overlay for readability. Off keeps the transparent overlay.",
        section = bingoSection,
        position = 3
    )
    default boolean gameOverlayBackground()
    {
        return false;
    }

    @ConfigItem(
        keyName = "enableBingoMetricTracking",
        name = "Enable game metric tracking",
        description = "Track local XP, kill count, and clue metric progress for active bingo and Snakes & Ladders metric tiles.",
        section = bingoSection,
        position = 4
    )
    default boolean enableBingoMetricTracking()
    {
        return true;
    }

    @ConfigItem(
        keyName = "enableLifetimeLoot",
        name = "Send Lifetime Loot",
        description = "Opt in to send supported non-PvP loot stacks and their current RuneLite value to the clan Lifetime Loot record.",
        section = lifetimeLootSection,
        position = 0
    )
    default boolean enableLifetimeLoot()
    {
        return true;
    }

    @ConfigItem(
        keyName = "redactChatboxProofScreenshots",
        name = "Hide chat in proof screenshots",
        description = "Black out the chatbox area before bingo drop proof screenshots are uploaded.",
        section = bingoSection,
        position = 5
    )
    default boolean redactChatboxProofScreenshots()
    {
        return true;
    }

    @ConfigItem(
        keyName = "enableWomEventTracking",
        name = "Enable WOM event tracking",
        description = "Show active WOM group competitions and leaderboard progress inside RuneLite.",
        section = womSection,
        position = 0
    )
    default boolean enableWomEventTracking()
    {
        return false;
    }

    @ConfigItem(
        keyName = "submitWomRefreshOnLogout",
        name = "Submit WOM refresh on logout",
        description = "Automatically request a WOM player update when you log out or hop worlds.",
        section = womSection,
        position = 1
    )
    default boolean submitWomRefreshOnLogout()
    {
        return false;
    }

    @Range(min = 30, max = 3600)
    @ConfigItem(
        keyName = "womRefreshSeconds",
        name = "Competition refresh interval (seconds)",
        description = "How often to refresh active WOM competitions, in seconds.",
        section = womSection,
        position = 2
    )
    default int womRefreshSeconds()
    {
        return 180;
    }

    @Range(min = 1, max = 120)
    @ConfigItem(
        keyName = "womWarningMinutesBeforeEnd",
        name = "Competition warning (minutes)",
        description = "Warn to refresh WOM hiscores when an active event is near its end.",
        section = womSection,
        position = 3
    )
    default int womWarningMinutesBeforeEnd()
    {
        return 15;
    }

    @Range(min = 3, max = 25)
    @ConfigItem(
        keyName = "womLeaderboardSize",
        name = "Leaderboard rows",
        description = "How many leaderboard rows to show for each active WOM event.",
        section = womSection,
        position = 4
    )
    default int womLeaderboardSize()
    {
        return 10;
    }

    @ConfigItem(
        keyName = "dayFirstDates",
        name = "Use DD/MM/YY dates",
        description = "Display dates in DD/MM/YY format instead of your system date order.",
        section = displaySection,
        position = 0
    )
    default boolean dayFirstDates()
    {
        return false;
    }

    @ConfigItem(
        keyName = "twentyFourHourTime",
        name = "Use 24-hour time",
        description = "Display times with a 24-hour clock instead of AM/PM.",
        section = displaySection,
        position = 1
    )
    default boolean twentyFourHourTime()
    {
        return false;
    }

    @ConfigItem(
        keyName = "discordChatTextColor",
        name = "Discord chat text color",
        description = "Choose the text color for Discord messages relayed into clan chat. Relay display does not change who can send or receive messages.",
        section = displaySection,
        position = 2
    )
    default Color discordChatTextColor()
    {
        return new Color(0x5865F2);
    }

    @ConfigItem(
        keyName = "enableLocationHeartbeat",
        name = "Live location",
        description = "Shares your world and map coordinates periodically only while joined to clan chat, Private Chat is On or Friends, and you are outside the Wilderness. Disable to stop sharing.",
        section = privacySection,
        position = 0
    )
    default boolean enableLocationHeartbeat()
    {
        return true;
    }

    @ConfigItem(
        keyName = "debug",
        name = "Debug logging",
        description = "Log transport details and quiet outcomes to the RuneLite log.",
        section = advancedSection,
        position = 0
    )
    default boolean debug()
    {
        return false;
    }
}
