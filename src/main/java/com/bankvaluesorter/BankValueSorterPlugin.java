package com.bankvaluesorter;

import javax.inject.Inject;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import net.runelite.api.*;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.events.GameTick;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.*;

@PluginDescriptor(name="Bank Value Sorter", description="Read-only ranked bank value view", enabledByDefault=false)
public class BankValueSorterPlugin extends Plugin {
 @Inject private Client client;
 @Inject private ItemManager items;
 @Inject private OverlayManager overlays;
 @Inject private MouseManager mouse;
 private volatile List<Entry> ranked = Collections.emptyList();
 private volatile Rectangle button = new Rectangle(), panel = new Rectangle(), mode = new Rectangle(), next = new Rectangle(), prev = new Rectangle();
 private volatile boolean active, individual, open;
 private volatile int page;
 private final View view = new View();
 private final MouseAdapter listener = new MouseAdapter() {
  @Override public MouseEvent mousePressed(MouseEvent e) {
   if (!open) return e;
   java.awt.Point p = e.getPoint();
   if (button.contains(p)) { if(e.getButton()==MouseEvent.BUTTON1) {active=!active; page=0;} e.consume(); }
   else if (active && panel.contains(p)) {
    if(e.getButton()==MouseEvent.BUTTON1) {
     if(mode.contains(p)) { individual=!individual; page=0; }
     else if(next.contains(p)) page++;
     else if(prev.contains(p)) page=Math.max(0,page-1);
    }
    e.consume();
   }
   return e;
  }
  @Override public MouseEvent mouseReleased(MouseEvent e) { if(open && (button.contains(e.getPoint()) || active && panel.contains(e.getPoint()))) e.consume(); return e; }
  @Override public MouseEvent mouseClicked(MouseEvent e) { if(open && (button.contains(e.getPoint()) || active && panel.contains(e.getPoint()))) e.consume(); return e; }
  @Override public MouseEvent mouseDragged(MouseEvent e) { if(open && active && panel.contains(e.getPoint())) e.consume(); return e; }
 };
 @Override protected void startUp() { overlays.add(view); mouse.registerMouseListener(listener); }
 @Override protected void shutDown() { mouse.unregisterMouseListener(listener); overlays.remove(view); active=false; open=false; ranked=Collections.emptyList(); }
 @Subscribe public void onGameTick(GameTick event) {
  Widget w=client.getWidget(InterfaceID.Bankmain.ITEMS_CONTAINER);
  open=w!=null && !w.isHidden();
  if(!open) {active=false; page=0; ranked=Collections.emptyList(); return;}
  ItemContainer bank=client.getItemContainer(InventoryID.BANK);
  if(bank==null) { ranked=Collections.emptyList(); return; }
  List<Entry> result=new ArrayList<>();
  for(Item item:bank.getItems()) {
   if(item.getId()<=0 || item.getQuantity()<=0) continue;
   int price=items.getItemPrice(item.getId());
   if(price<=0) continue;
   result.add(new Entry(item.getId(),item.getQuantity(),price,items.getItemComposition(item.getId()).getName()));
  }
  ranked=Collections.unmodifiableList(result);
 }
 private static class Entry {
  final int id, qty, price; final String name;
  Entry(int id,int qty,int price,String name){this.id=id;this.qty=qty;this.price=price;this.name=name;}
  long total(){return (long)qty*price;}
 }
 private static String gp(long n){return String.format(Locale.US,"%,d",n);}
 private class View extends Overlay {
  View(){setPosition(OverlayPosition.DYNAMIC);setLayer(OverlayLayer.ABOVE_WIDGETS);}
  @Override public Dimension render(Graphics2D g){
   Widget w=client.getWidget(InterfaceID.Bankmain.ITEMS_CONTAINER);
   Widget title=client.getWidget(InterfaceID.Bankmain.TITLE);
   if(!open || w==null || w.isHidden() || title==null || title.isHidden()) return null;
   Rectangle b=w.getBounds(), t=title.getBounds();
   if(b.width<120 || b.height<80) return null;
   button=new Rectangle(b.x+4,t.y,76,20);
   drawButton(g,button,active?"Close value":"Value tab");
   if(!active) return null;
   panel=new Rectangle(b);
   g.setColor(new Color(40,33,25));g.fill(panel);g.setColor(new Color(150,119,73));g.draw(panel);
   Graphics2D c=(Graphics2D)g.create();c.clip(panel);
   mode=new Rectangle(b.x+5,b.y+5,145,22);drawButton(c,mode,individual?"Sort: unit price":"Sort: stack value");
   List<Entry> list=new ArrayList<>(ranked);
   list.sort(Comparator.comparingLong((Entry e)->individual?e.price:e.total()).reversed().thenComparing(e->e.name));
   int rows=Math.max(1,(b.height-58)/38), pages=Math.max(1,(list.size()+rows-1)/rows);page=Math.min(page,pages-1);
   for(int i=0;i<rows && page*rows+i<list.size();i++){
    Entry e=list.get(page*rows+i);int y=b.y+31+i*38;
    c.setColor(new Color(65,53,39));c.fillRect(b.x+4,y,b.width-8,36);
    c.drawImage(items.getImage(e.id,e.qty,false),b.x+6,y,null);
    c.setColor(new Color(255,220,145));c.drawString(e.name,b.x+45,y+14);
    c.setColor(Color.WHITE);c.drawString(gp(e.qty)+" x "+gp(e.price)+" = "+gp(e.total())+" gp",b.x+45,y+29);
   }
   prev=new Rectangle(b.x+5,b.y+b.height-24,55,20);next=new Rectangle(b.x+b.width-60,b.y+b.height-24,55,20);
   drawButton(c,prev,"Prev");drawButton(c,next,"Next");c.setColor(Color.WHITE);c.drawString((page+1)+" / "+pages,b.x+68,b.y+b.height-9);c.dispose();return null;
  }
  private void drawButton(Graphics2D g,Rectangle r,String s){g.setColor(new Color(85,68,45));g.fill(r);g.setColor(new Color(220,184,112));g.draw(r);g.drawString(s,r.x+5,r.y+14);}
 }
}
