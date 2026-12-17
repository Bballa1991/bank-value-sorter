package com.bankvaluesorter;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.events.GameTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;

@PluginDescriptor(
    name = "Bank Value Sorter",
    description = "Read-only ranked bank value view"
)
public class BankValueSorterPlugin extends Plugin
{
    @Inject
    private Client client;

    @Inject
    private ItemManager itemManager;

    @Inject
    private OverlayManager overlayManager;

    @Inject
    private MouseManager mouseManager;

    private volatile List<BankEntry> entries = Collections.emptyList();
    private volatile Rectangle toggleButton = new Rectangle();
    private volatile Rectangle panelBounds = new Rectangle();
    private volatile Rectangle sortButton = new Rectangle();
    private volatile Rectangle nextButton = new Rectangle();
    private volatile Rectangle previousButton = new Rectangle();
    private volatile boolean viewActive;
    private volatile boolean sortByUnitPrice;
    private volatile boolean bankOpen;
    private volatile int page;
    private int selectedTab = -1;

    private static final int[] BANK_TAB_COUNTS =
    {
        VarbitID.BANK_TAB_1, VarbitID.BANK_TAB_2, VarbitID.BANK_TAB_3,
        VarbitID.BANK_TAB_4, VarbitID.BANK_TAB_5, VarbitID.BANK_TAB_6,
        VarbitID.BANK_TAB_7, VarbitID.BANK_TAB_8, VarbitID.BANK_TAB_9
    };
    private final BankValueOverlay overlay = new BankValueOverlay();

    private final MouseAdapter mouseListener = new MouseAdapter()
    {
        @Override
        public MouseEvent mousePressed(MouseEvent event)
        {
            if (!bankOpen)
            {
                return event;
            }

            Point position = event.getPoint();
            if (toggleButton.contains(position))
            {
                if (event.getButton() == MouseEvent.BUTTON1)
                {
                    viewActive = !viewActive;
                    page = 0;
                }
                event.consume();
            }
            else if (viewActive && panelBounds.contains(position))
            {
                if (event.getButton() == MouseEvent.BUTTON1)
                {
                    if (sortButton.contains(position))
                    {
                        sortByUnitPrice = !sortByUnitPrice;
                        page = 0;
                    }
                    else if (nextButton.contains(position))
                    {
                        page++;
                    }
                    else if (previousButton.contains(position))
                    {
                        page = Math.max(0, page - 1);
                    }
                }
                event.consume();
            }
            return event;
        }

        @Override
        public MouseEvent mouseReleased(MouseEvent event)
        {
            return consumeOverlayClick(event);
        }

        @Override
        public MouseEvent mouseClicked(MouseEvent event)
        {
            return consumeOverlayClick(event);
        }

        @Override
        public MouseEvent mouseDragged(MouseEvent event)
        {
            if (bankOpen && viewActive && panelBounds.contains(event.getPoint()))
            {
                event.consume();
            }
            return event;
        }
    };

    private MouseEvent consumeOverlayClick(MouseEvent event)
    {
        if (bankOpen && (toggleButton.contains(event.getPoint())
            || (viewActive && panelBounds.contains(event.getPoint()))))
        {
            event.consume();
        }
        return event;
    }

    @Override
    protected void startUp()
    {
        overlayManager.add(overlay);
        mouseManager.registerMouseListener(mouseListener);
    }

    @Override
    protected void shutDown()
    {
        mouseManager.unregisterMouseListener(mouseListener);
        overlayManager.remove(overlay);
        viewActive = false;
        bankOpen = false;
        entries = Collections.emptyList();
    }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        Widget bankWidget = client.getWidget(InterfaceID.Bankmain.ITEMS_CONTAINER);
        bankOpen = bankWidget != null && !bankWidget.isHidden();
        if (!bankOpen)
        {
            viewActive = false;
            selectedTab = -1;
            page = 0;
            entries = Collections.emptyList();
            return;
        }

        ItemContainer bank = client.getItemContainer(InventoryID.BANK);
        if (bank == null)
        {
            entries = Collections.emptyList();
            return;
        }

        int currentTab = client.getVarbitValue(VarbitID.BANK_CURRENTTAB);
        if (currentTab != selectedTab)
        {
            selectedTab = currentTab;
            page = 0;
        }

        Item[] bankItems = bank.getItems();
        int startIndex = 0;
        int endIndex = bankItems.length;

        // Tab zero is the full bank. Native numbered tabs occupy consecutive
        // ranges in the bank container, including zero-quantity placeholders.
        if (currentTab > 0 && currentTab <= BANK_TAB_COUNTS.length)
        {
            for (int tabIndex = 0; tabIndex < currentTab - 1; tabIndex++)
            {
                startIndex += client.getVarbitValue(BANK_TAB_COUNTS[tabIndex]);
            }
            endIndex = startIndex + client.getVarbitValue(BANK_TAB_COUNTS[currentTab - 1]);
            startIndex = Math.min(startIndex, bankItems.length);
            endIndex = Math.min(endIndex, bankItems.length);
        }
        else if (currentTab != 0)
        {
            // Special storage interfaces are not ordinary bank tabs.
            entries = Collections.emptyList();
            return;
        }

        List<BankEntry> updatedEntries = new ArrayList<>();
        for (int itemIndex = startIndex; itemIndex < endIndex; itemIndex++)
        {
            Item item = bankItems[itemIndex];
            if (item.getId() <= 0 || item.getQuantity() <= 0)
            {
                continue;
            }

            long unitPrice = itemManager.getItemPrice(item.getId());
            if (unitPrice <= 0)
            {
                continue;
            }

            String name = itemManager.getItemComposition(item.getId()).getName();
            updatedEntries.add(new BankEntry(item.getId(), item.getQuantity(), unitPrice, name));
        }
        entries = Collections.unmodifiableList(updatedEntries);
    }

    private static final class BankEntry
    {
        private final int itemId;
        private final int quantity;
        private final long unitPrice;
        private final String name;

        private BankEntry(int itemId, int quantity, long unitPrice, String name)
        {
            this.itemId = itemId;
            this.quantity = quantity;
            this.unitPrice = unitPrice;
            this.name = name;
        }

        private long totalValue()
        {
            return quantity * unitPrice;
        }
    }

    private static String formatGp(long value)
    {
        return String.format(Locale.US, "%,d", value);
    }

    private final class BankValueOverlay extends Overlay
    {
        private static final int ROW_HEIGHT = 38;

        private BankValueOverlay()
        {
            setPosition(OverlayPosition.DYNAMIC);
            setLayer(OverlayLayer.ABOVE_WIDGETS);
        }

        @Override
        public Dimension render(Graphics2D graphics)
        {
            Widget bankWidget = client.getWidget(InterfaceID.Bankmain.ITEMS_CONTAINER);
            Widget titleWidget = client.getWidget(InterfaceID.Bankmain.TITLE);
            Widget helpWidget = client.getWidget(InterfaceID.Bankmain.BANK_TUT);
            if (!bankOpen || bankWidget == null || bankWidget.isHidden())
            {
                toggleButton = new Rectangle();
                panelBounds = new Rectangle();
                return null;
            }

            Rectangle bounds = bankWidget.getBounds();
            if (bounds.width < 120 || bounds.height < 80)
            {
                toggleButton = new Rectangle();
                panelBounds = new Rectangle();
                return null;
            }

            String toggleLabel = viewActive ? "Close" : "Value";
            int buttonWidth = Math.max(graphics.getFontMetrics().stringWidth("Value"),
                graphics.getFontMetrics().stringWidth("Close")) + 12;
            int buttonHeight = 20;
            Rectangle candidate;

            // The title widget spans much of the header, including empty space.
            // Do not use its full bounds as a collision test.
            Rectangle helpBounds = helpWidget != null && !helpWidget.isHidden()
                ? helpWidget.getBounds() : new Rectangle();
            if (helpBounds.width > 0 && helpBounds.height > 0)
            {
                candidate = new Rectangle(helpBounds.x + helpBounds.width + 4,
                    helpBounds.y + (helpBounds.height - buttonHeight) / 2,
                    buttonWidth, buttonHeight);
            }
            else
            {
                // Reserve the left-hand header area for native bank controls.
                int headerY = titleWidget != null && !titleWidget.isHidden()
                    ? titleWidget.getBounds().y : bounds.y - 68;
                candidate = new Rectangle(bounds.x + 80, Math.max(0, headerY),
                    buttonWidth, buttonHeight);
            }

            // If the header is too narrow, use the upper-right item area instead.
            if (candidate.x < 0 || candidate.y < 0
                || candidate.x + candidate.width > bounds.x + bounds.width
                || candidate.x + candidate.width > bounds.x + bounds.width / 2 - 65)
            {
                candidate = new Rectangle(bounds.x + bounds.width - buttonWidth - 20,
                    bounds.y + 4, buttonWidth, buttonHeight);
            }

            toggleButton = candidate;
            drawButton(graphics, toggleButton, toggleLabel);
            if (!viewActive)
            {
                panelBounds = new Rectangle();
                return null;
            }

            panelBounds = new Rectangle(bounds);
            Graphics2D panelGraphics = (Graphics2D) graphics.create();
            try
            {
                panelGraphics.clip(bounds);
                panelGraphics.setColor(new Color(40, 33, 25));
                panelGraphics.fill(bounds);
                panelGraphics.setColor(new Color(150, 119, 73));
                panelGraphics.draw(bounds);

                sortButton = new Rectangle(bounds.x + 5, bounds.y + 5, 145, 22);
                drawButton(panelGraphics, sortButton,
                    sortByUnitPrice ? "Sort: unit price" : "Sort: stack value");

                List<BankEntry> sortedEntries = new ArrayList<>(entries);
                boolean unitPriceMode = sortByUnitPrice;
                sortedEntries.sort(Comparator.comparingLong(
                    (BankEntry entry) -> unitPriceMode ? entry.unitPrice : entry.totalValue())
                    .reversed().thenComparing(entry -> entry.name));

                int rowsPerPage = Math.max(1, (bounds.height - 58) / ROW_HEIGHT);
                int pageCount = Math.max(1, (sortedEntries.size() + rowsPerPage - 1) / rowsPerPage);
                page = Math.min(page, pageCount - 1);
                int currentPage = page;

                for (int row = 0; row < rowsPerPage; row++)
                {
                    int entryIndex = currentPage * rowsPerPage + row;
                    if (entryIndex >= sortedEntries.size())
                    {
                        break;
                    }
                    drawEntry(panelGraphics, bounds, sortedEntries.get(entryIndex), row);
                }

                previousButton = new Rectangle(bounds.x + 5, bounds.y + bounds.height - 24, 55, 20);
                nextButton = new Rectangle(bounds.x + bounds.width - 60, bounds.y + bounds.height - 24, 55, 20);
                drawButton(panelGraphics, previousButton, "Prev");
                drawButton(panelGraphics, nextButton, "Next");
                panelGraphics.setColor(Color.WHITE);
                panelGraphics.drawString((currentPage + 1) + " / " + pageCount,
                    bounds.x + 68, bounds.y + bounds.height - 9);
            }
            finally
            {
                panelGraphics.dispose();
            }
            return null;
        }

        private void drawEntry(Graphics2D graphics, Rectangle bounds, BankEntry entry, int row)
        {
            int y = bounds.y + 31 + row * ROW_HEIGHT;
            graphics.setColor(new Color(65, 53, 39));
            graphics.fillRect(bounds.x + 4, y, bounds.width - 8, ROW_HEIGHT - 2);
            graphics.drawImage(itemManager.getImage(entry.itemId, entry.quantity, false),
                bounds.x + 6, y, null);
            graphics.setColor(new Color(255, 220, 145));
            graphics.drawString(entry.name, bounds.x + 45, y + 14);
            graphics.setColor(Color.WHITE);
            graphics.drawString(formatGp(entry.quantity) + " x " + formatGp(entry.unitPrice)
                + " = " + formatGp(entry.totalValue()) + " gp", bounds.x + 45, y + 29);
        }

        private void drawButton(Graphics2D graphics, Rectangle bounds, String label)
        {
            graphics.setColor(new Color(85, 68, 45));
            graphics.fill(bounds);
            graphics.setColor(new Color(220, 184, 112));
            graphics.draw(bounds);
            graphics.drawString(label, bounds.x + 5, bounds.y + 14);
        }
    }
}
