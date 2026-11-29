package com.parentsguild.parentsguild;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable view of the connected website notification inbox. */
public final class ParentsGuildInboxState
{
    private final int unreadCount;
    private final long throughId;
    private final List<Item> items;

    public ParentsGuildInboxState(int unreadCount, long throughId, List<Item> items)
    {
        this.unreadCount = unreadCount;
        this.throughId = throughId;
        this.items = Collections.unmodifiableList(new ArrayList<>(items == null ? Collections.emptyList() : items));
    }

    public int getUnreadCount()
    {
        return unreadCount;
    }

    public long getThroughId()
    {
        return throughId;
    }

    public List<Item> getItems()
    {
        return items;
    }

    public static final class Item
    {
        private final String id;
        private final String title;
        private final String message;
        private final String target;
        private final String createdAt;
        private final boolean read;

        public Item(String id, String title, String message, String target, String createdAt, boolean read)
        {
            this.id = id;
            this.title = title;
            this.message = message;
            this.target = target;
            this.createdAt = createdAt;
            this.read = read;
        }

        public String getId()
        {
            return id;
        }

        public String getTitle()
        {
            return title;
        }

        public String getMessage()
        {
            return message;
        }

        public String getTarget()
        {
            return target;
        }

        public String getCreatedAt()
        {
            return createdAt;
        }

        public boolean isRead()
        {
            return read;
        }
    }
}
