package com.parentsguild.parentsguild;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;

/** Flow rows whose preferred height includes wrapped controls. */
class ParentsGuildWrapLayout extends FlowLayout
{
    ParentsGuildWrapLayout()
    {
        super(FlowLayout.LEFT, 6, 4);
    }

    @Override
    public Dimension preferredLayoutSize(Container parent)
    {
        return preferredLayoutSize(parent, parent.getWidth() > 0 ? parent.getWidth() : 620);
    }

    Dimension preferredLayoutSize(Container parent, int targetWidth)
    {
        synchronized (parent.getTreeLock())
        {
            final Insets insets = parent.getInsets();
            final int available = Math.max(1, targetWidth
                - insets.left - insets.right - getHgap() * 2);
            int rowWidth = 0, rowHeight = 0, width = 0, height = 0;
            for (Component component : parent.getComponents())
            {
                if (!component.isVisible()) continue;
                Dimension size = component.getPreferredSize();
                if (rowWidth > 0 && rowWidth + getHgap() + size.width > available)
                {
                    width = Math.max(width, rowWidth);
                    height += rowHeight + getVgap();
                    rowWidth = rowHeight = 0;
                }
                rowWidth += (rowWidth > 0 ? getHgap() : 0) + size.width;
                rowHeight = Math.max(rowHeight, size.height);
            }
            return new Dimension(Math.max(width, rowWidth) + insets.left + insets.right + getHgap() * 2,
                height + rowHeight + insets.top + insets.bottom + getVgap() * 2);
        }
    }

    @Override
    public Dimension minimumLayoutSize(Container parent)
    {
        Dimension size = preferredLayoutSize(parent);
        return new Dimension(0, size.height);
    }
}
