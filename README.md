# ParentsGuild

Keep up with your clan, take event attendance, and play Bingo or Snakes & Ladders without leaving RuneLite.

## Features

- **Clan profile:** your rank and rank icon, points, points tier, next tier, announcements, and quick links.
- **Connected website links:** open the website or My Profile using your Discord connection. Links still open normally if you are disconnected or sign-in fails.
- **Personal notifications:** proof approvals and denials, starting-baseline reminders, and upcoming event reminders, with an unread count and read history.
- **Upcoming events:** countdowns, local start/end times, locations, and a timeline. Request to host an event from the Events tab.
- **Event attendance:** record nearby active clan members, review when they were seen, copy the list, or submit it for admin approval.
- **Bingo and Snakes & Ladders:** open your team's board in a separate window, with tile artwork, progress, rules, and task details. Snakes & Ladders also shows routes and team positions.
- **Screenshot proof:** submit proof from a tile's yellow camera button, with optional chat hiding and upload-status feedback.
- **Automatic drop tracking:** eligible game drops can submit proof automatically. Local XP, kill-count, clue, and supported metric gains are tracked alongside Wise Old Man progress.
- **Team coordination:** mark a tile as **Working on This** and see which teammates are working on it, with online/offline indicators when clan-chat presence is available.
- **Game overlay:** a resizable on-screen label with your game, team, time, and current task. Text wraps to fit, with adjustable font size and an optional background.
- **Wise Old Man competitions:** leaderboards, your event rank, gains, and gap to the next player. Large values use compact notation; hover to see the full number.
- **Discord chat relay:** read relayed Discord messages in game and relay clan chat and supported clan announcements to Discord, when enabled for your clan.
- **Lifetime Loot:** send supported non-PvP loot to the clan's shared loot record.
- **Live location sharing:** share your location with the clan, with in-game privacy checks and a setting to turn it off.
- **Display preferences:** choose day-first dates, a 24-hour clock, and the color of relayed Discord messages.

## Get Started

1. Find **ParentsGuild** in RuneLite's Plugin Hub and enable it.
2. In the plugin settings, enter the website URL provided by your clan in **Website base URL**.
3. Log into the RuneScape account linked to your clan profile.
4. Open the plugin's **Profile** tab and select **Connect Discord**. Check your Discord DMs, or the clan bot channel if DMs are unavailable.

Approval allows that RuneLite installation to submit attendance for review and sign into your member website account. **Only approve a request if you just clicked Connect Discord in your own RuneLite client. Deny unexpected requests.**

Once connected, the button turns green and says **Discord Connected**. Website and **My Profile** quick links use that connection automatically. Open **Notifications** to read your updates or mark them as read.

## Clan Games

The **Bingo** or **S&L** tab appears when you are participating in an available game. Open the board to view your team's tasks and progress. Use **Fit Board** to fit the whole board in the window, or **Current Task** to jump to your active task.

- Hover over a tile for its rules. Click it to open the details sidebar.
- Use **Working on This** to tell your team what you are doing. This does not reserve the tile or stop others contributing. Working markers are not shared with opposing teams.
- Use the yellow camera button on proof tiles to capture and upload a screenshot. **Hide chat in proof screenshots** controls whether chat is hidden during capture.
- Yellow means proof is awaiting approval. Green means the tile is completed. Pending XP/KC awaiting Wise Old Man is separate from pending proof.
- NPC drops are tracked automatically. Keep RuneLite's **Loot Tracker** enabled for supported rewards such as raids, Barrows and clue caskets. Bingo and Lifetime Loot no longer treat items entering your inventory as drops.
- Check that your proof appears within a minute. If RuneLite doesn't report the reward or the proof is missing, use the tile's camera button.
- Use **Refresh / Retry** to refresh board data or retry a timed-out proof when a retry is offered.

### XP and Kill-Count Tasks

Wise Old Man adds and confirms metric progress. Local gains can appear as pending while waiting for WOM to catch up; they are not proof claims needing admin approval.

If a Snakes & Ladders task warns that your starting baseline is missing, **log out, click Update WOM, then log back in after the update**. Each new visit can require a new baseline, even when you return to the same square. Follow the warning before starting that task.

**Refresh / Retry** updates the board. **Update WOM** updates account progress. They do different jobs.

## Events and Attendance

**Upcoming events** shows what is coming up, how long until it starts, and where to meet. **Request to host event** opens the clan's event-request page.

To take attendance:

1. Open **Events > Take Attendance** and click **Start Attendance**.
2. Keep recording while clan members are visible in your area. The list records when each tracked member was first and last seen. Tracking pauses while you are logged out.
3. Click **Attendance Running** to stop, then confirm. The roster is kept; use **Resume Attendance** to continue or **Start New Session** to begin again.
4. Use the clipboard icon at the bottom-right of the list to copy attendance, or choose **Submit Attendance**.
5. Enter an event name, choose **Social** or **Other**, and check **Hosted by**. It starts with your logged-in RSN and can be edited.
6. Submit for admin approval. Discord must be connected to submit; the request stays pending until an admin approves it.

## Settings and Privacy

Use **Clan Games** settings for drop/metric tracking and the game overlay. **Competitions** controls WOM leaderboards and optional update requests on logout or world hopping. **Display** controls date, time, and relay-text preferences.

Lifetime Loot is normally sent in batches about every five minutes. Game XP/KC progress goes on the next sync instead of waiting for that batch. Turn off **Send Lifetime Loot** if you do not want to contribute to that record.

Live location is only shared while logged in, in the configured clan chat, with Private Chat set to **On** or **Friends**, and outside the Wilderness. Turn off **Live location** under **Privacy** to stop sharing.

Relayed Discord messages are visible in game only to people using the plugin. Old Discord messages are not replayed when you log in.

## Changelog

### Team notes, clearer boards and notifications

- **Team notes:** Connect Discord from Profile, then hover over a tile and click the notebook to share a plan or ask for help. Bingo teams can also mark a tile as a priority.
- **Snakes & Ladders:** Gold arrows show where the next row starts. Hover over a route marker to trace its path, click to pin it, or select **Show all paths**. Your team's moves briefly highlight the route taken.
- **Easier-to-read tiles:** The current task has a stronger gold outline. Hovering fades team pieces so you can see the artwork underneath. Snakes & Ladders no longer marks squares as permanently complete because you can land on them again.
- **Proof uploads:** Hover over the camera to see what it does. The board and website buttons now line up in the sidebar.
- **Notifications:** Newest messages appear first. Use the X to dismiss a single notification. Long messages no longer push the Open button out of view.
- **Events and controls:** The gold **Request to Host Event** button stays above upcoming events. The refresh icon no longer relies on a font symbol that could display incorrectly on macOS.
- **Clan coffer:** Relayed coffer messages now include the GP amount when the game provides it, so your clan website can match deposits to game buy-ins.

### Automatic proof recovery and board updates

- Matching drops show a brief upload message, then a receipt when the website accepts the proof. Submission does not mean approval.
- On supported websites, temporary failures retry twice with the original screenshot. If the receipt is still unknown, check tile activity before submitting manually.
- If tile artwork fails to load, the plugin automatically retries after one minute, even if the board hasn't changed. No manual refresh is needed.
- Completed Bingo tiles are dimmed so unfinished tasks stand out. Checkmarks and progress stay bright. Snakes & Ladders is unchanged.

### Reward counts and larger item grids

- Matching stacks in one reward now count toward the full quantity in Clan Games and Lifetime Loot. Separate drops in the same second also count independently.
- The sidebar warns you when automatic loot tracking is configured but RuneLite's Loot Tracker is off. The warning clears when you enable it. NPC drops still work without it.
- Multi-item tiles now show up to nine icons. Five or six items fit in two rows, and seven to nine use three rows.

### Loot tracking and board artwork

- **Fewer false proofs:** Bingo, Snakes & Ladders and Lifetime Loot no longer count an item just because it appeared in your inventory. Withdrawing gear, unequipping it or reclaiming it no longer triggers an inventory-based submission. Old inventory-only entries waiting to upload are skipped.
- **Automatic rewards:** NPC drops still work without RuneLite's Loot Tracker. Enable **Loot Tracker** for supported raid, chest and clue rewards. NPC drops are counted through one source only, and PvP loot keys are excluded. Use the yellow camera button if a reward isn't tracked.
- **Sharper artwork:** Single-item and multi-item tiles now use high-resolution website images. The plugin caches them between sessions and shows RuneLite icons while they load or if they're unavailable.
- **Correct metric icons:** Changing an item tile to a skill or boss task now shows the metric icon instead of the previous item.
