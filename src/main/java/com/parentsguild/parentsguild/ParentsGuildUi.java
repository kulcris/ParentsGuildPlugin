package com.parentsguild.parentsguild;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.beans.PropertyChangeListener;
import javax.swing.event.ChangeListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JTextArea;

final class ParentsGuildUi
{
    static final Color BACKGROUND = new Color(30, 30, 30);
    static final Color CARD = new Color(38, 38, 38);
    static final Color BORDER = new Color(88, 88, 88);
    static final Color ACCENT = new Color(222, 184, 73);
    static final Color OVERLAY_BACKGROUND = new Color(BACKGROUND.getRed(), BACKGROUND.getGreen(), BACKGROUND.getBlue(), 190);
    static final Color OVERLAY_BORDER = new Color(BORDER.getRed(), BORDER.getGreen(), BORDER.getBlue(), 170);
    private static final Color HOVER_CARD = new Color(52, 52, 50);
    private static final Color HOVER_ACCENT = new Color(234, 201, 108);
    private static final Color PRESSED_ACCENT = new Color(200, 163, 62);
    private static final Color DISABLED_BACKGROUND = new Color(48, 48, 48);
    private static final Color CONNECTED_BACKGROUND = new Color(48, 105, 74);
    private static final Color CONNECTED_BORDER = new Color(82, 164, 112);
    private static final Color DISCONNECTED_BACKGROUND = new Color(128, 57, 57);
    private static final Color DISCONNECTED_BORDER = new Color(192, 88, 82);
    static final Color MUTED = new Color(178, 173, 157);
    static final Color TEXT = new Color(230, 230, 230);

    private ParentsGuildUi()
    {
    }

    static void styleButton(AbstractButton button, boolean primary)
    {
        button.putClientProperty("parentsguild.primaryButton", primary);
        PropertyChangeListener listener = (PropertyChangeListener) button.getClientProperty("parentsguild.buttonStyleListener");
        if (listener == null)
        {
            listener = event -> {
                String property = event.getPropertyName();
                if ("enabled".equals(property) || "text".equals(property) || "font".equals(property)
                    || "model".equals(property) || "parentsguild.primaryButton".equals(property))
                {
                    if ("model".equals(property))
                    {
                        attachButtonModelListener(button);
                    }
                    updateButtonStyle(button);
                }
            };
            button.putClientProperty("parentsguild.buttonStyleListener", listener);
            button.addPropertyChangeListener(listener);
            attachButtonModelListener(button);
            button.addFocusListener(new FocusAdapter()
            {
                @Override public void focusGained(FocusEvent event)
                {
                    button.putClientProperty("parentsguild.focused", true);
                    updateButtonStyle(button);
                }
                @Override public void focusLost(FocusEvent event)
                {
                    button.putClientProperty("parentsguild.focused", false);
                    updateButtonStyle(button);
                }
            });
        }
        button.setRolloverEnabled(true);
        button.setFocusPainted(false);
        updateButtonStyle(button);
        button.setMinimumSize(new Dimension(0, 30));
    }

    static void styleConnectionButton(AbstractButton button, boolean connected)
    {
        button.putClientProperty("parentsguild.connectionState", connected);
        styleButton(button, false);
    }

    private static void attachButtonModelListener(AbstractButton button)
    {
        ChangeListener oldListener = (ChangeListener) button.getClientProperty("parentsguild.buttonModelStyleListener");
        javax.swing.ButtonModel oldModel = (javax.swing.ButtonModel) button.getClientProperty("parentsguild.buttonStyleModel");
        if (oldListener != null && oldModel != null) oldModel.removeChangeListener(oldListener);
        ChangeListener listener = event -> updateButtonStyle(button);
        button.putClientProperty("parentsguild.buttonModelStyleListener", listener);
        javax.swing.ButtonModel model = button.getModel();
        button.putClientProperty("parentsguild.buttonStyleModel", model);
        model.addChangeListener(listener);
    }

    private static void updateButtonStyle(AbstractButton button)
    {
        boolean primary = Boolean.TRUE.equals(button.getClientProperty("parentsguild.primaryButton"));
        boolean selected = button.getModel().isSelected();
        boolean enabled = button.isEnabled();
        boolean hovered = button.getModel().isRollover();
        boolean pressed = button.getModel().isPressed() && button.getModel().isArmed();
        boolean focused = button.isFocusOwner() || Boolean.TRUE.equals(button.getClientProperty("parentsguild.focused"));
        Object connectionState = button.getClientProperty("parentsguild.connectionState");
        boolean connectionButton = connectionState instanceof Boolean;
        boolean connected = Boolean.TRUE.equals(connectionState);
        Font baseFont = button.getFont();
        if (baseFont != null)
        {
            int style = primary && enabled ? baseFont.getStyle() | Font.BOLD : baseFont.getStyle() & ~Font.BOLD;
            Font styledFont = baseFont.deriveFont(style);
            if (!styledFont.equals(baseFont)) button.setFont(styledFont);
        }
        button.setForeground(!enabled ? MUTED : connectionButton ? TEXT : primary ? BACKGROUND : TEXT);
        Color fill = !enabled ? DISABLED_BACKGROUND : connectionButton
            ? connected ? CONNECTED_BACKGROUND : DISCONNECTED_BACKGROUND
            : primary ? ACCENT : CARD;
        if (enabled && !connectionButton)
        {
            if (pressed) fill = primary ? PRESSED_ACCENT : BACKGROUND;
            else if (hovered) fill = primary ? HOVER_ACCENT : HOVER_CARD;
        }
        button.setBackground(fill);
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(!enabled ? BORDER : focused ? ACCENT : connectionButton
                ? connected ? CONNECTED_BORDER : DISCONNECTED_BORDER
                : selected || primary || hovered || focused ? ACCENT : BORDER),
            BorderFactory.createEmptyBorder(4, 9, 4, 9)));
        button.setPreferredSize(null);
        Dimension measured = button.getPreferredSize();
        int width = measured == null ? 0 : measured.width;
        button.setPreferredSize(new Dimension(Math.max(0, width), 30));
    }

    static JTextArea dialogMessage(String message)
    {
        JTextArea area = new JTextArea(message == null ? "" : message);
        area.setFont(new javax.swing.JLabel().getFont());
        area.setForeground(TEXT);
        area.setOpaque(false);
        area.setEditable(false);
        area.setFocusable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBorder(BorderFactory.createEmptyBorder(4, 0, 8, 0));
        fitWrappedText(area, 340);
        return area;
    }

    static javax.swing.Icon refreshIcon()
    {
        return new javax.swing.Icon()
        {
            @Override public int getIconWidth() { return 14; }
            @Override public int getIconHeight() { return 14; }

            @Override
            public void paintIcon(java.awt.Component component, java.awt.Graphics graphics, int x, int y)
            {
                java.awt.Graphics2D g = (java.awt.Graphics2D) graphics.create();
                try
                {
                    g.translate(x, y);
                    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(component.getForeground());
                    g.setStroke(new java.awt.BasicStroke(1.6F, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                    g.drawArc(2, 2, 10, 10, 30, 310);
                    g.drawPolyline(new int[]{8, 12, 12}, new int[]{5, 5, 1}, 3);
                }
                finally { g.dispose(); }
            }
        };
    }

    static javax.swing.Icon clipboardIcon()
    {
        return new javax.swing.Icon()
        {
            @Override public int getIconWidth() { return 16; }
            @Override public int getIconHeight() { return 18; }
            @Override public void paintIcon(java.awt.Component component, java.awt.Graphics graphics, int x, int y)
            {
                graphics.setColor(TEXT);
                graphics.drawRoundRect(x + 2, y + 3, 12, 14, 2, 2);
                graphics.setColor(CARD);
                graphics.fillRect(x + 5, y + 1, 6, 4);
                graphics.setColor(ACCENT);
                graphics.drawRect(x + 5, y + 1, 6, 4);
                for (int line = 8; line <= 14; line += 3) graphics.drawLine(x + 5, y + line, x + 11, y + line);
            }
        };
    }

    static void fitWrappedText(JTextArea area, int width)
    {
        int boundedWidth = Math.max(1, width);
        area.setPreferredSize(null);
        area.setSize(boundedWidth, Short.MAX_VALUE);
        int height = area.getPreferredSize().height;
        area.setPreferredSize(new Dimension(boundedWidth, height));
        area.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
    }

    static void watchWrappedTextWidth(JTextArea area)
    {
        area.putClientProperty("parentsguild.wrapWidth", -1);
        area.addComponentListener(new ComponentAdapter()
        {
            @Override
            public void componentResized(ComponentEvent event)
            {
                resizeWrappedText(area);
            }
        });
        area.addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.PARENT_CHANGED) != 0)
            {
                resizeWrappedText(area);
            }
        });
    }

    static void resizeWrappedText(JTextArea area)
    {
        int width = area.getWidth();
        if (width <= 1 && area.getParent() != null)
        {
            java.awt.Insets insets = area.getParent().getInsets();
            width = area.getParent().getWidth() - insets.left - insets.right;
        }
        if (width <= 1)
        {
            return;
        }
        Object measured = area.getClientProperty("parentsguild.wrapWidth");
        if (measured instanceof Integer && ((Integer) measured) == width)
        {
            return;
        }
        area.putClientProperty("parentsguild.wrapWidth", width);
        fitWrappedText(area, width);
        area.revalidate();
    }

    static void textChanged(JTextArea area)
    {
        area.putClientProperty("parentsguild.wrapWidth", -1);
        resizeWrappedText(area);
    }

    static String escapeHtml(String text)
    {
        return (text == null ? "" : text)
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");
    }

}
