package midplay.ui;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONException;
import cc.nnproject.json.JSONObject;
import java.util.Hashtable;
import java.util.Vector;
import javax.microedition.rms.RecordStoreException;
import midplay.model.MenuItem;
import midplay.store.Configuration;
import midplay.store.JsonRecordStore;
import midplay.util.Utils;

public class MenuManager {
  private static final int MENU_ID = 1;
  private static MenuManager instance;

  public static MenuManager getInstance() {
    if (instance == null) {
      instance = new MenuManager();
    }
    return instance;
  }

  private final JsonRecordStore storage;
  private final Hashtable actions;
  private final Vector menuItems;

  private MenuManager() {
    storage =
        new JsonRecordStore(
            Configuration.STORAGE_MENU, MENU_ID, createDefaultMenuJSON().toString());
    actions = new Hashtable();
    menuItems = new Vector();
    loadMenuConfig();
  }

  private JSONArray getMenuJSON() {
    try {
      return JSON.getArray(storage.load());
    } catch (JSONException e) {
    }
    return createDefaultMenuJSON();
  }

  private void loadMenuConfig() {
    JSONArray config = getMenuJSON();
    menuItems.removeAllElements();
    for (int i = 0; i < config.size(); i++) {
      JSONObject item = config.getObject(i);
      MenuItem menuItem =
          new MenuItem(
              item.getString("key"), item.getInt("order"), item.getBoolean("enabled", true));
      menuItems.addElement(menuItem);
    }
    removeMenuItem(Configuration.MENU_OPEN_URI);
    removeMenuItem(Configuration.MENU_NOW_PLAYING);
    // Leftover from an intermediate build that grouped web services in a "Web" submenu.
    removeMenuItem("menu.web");
    // The stopwatch menu entry was removed from the app.
    removeMenuItem("menu.timer");
    // The speed test menu entry was removed from the app.
    removeMenuItem("menu.speedtest");
    // The Wikipedia and weather sections were removed from the app.
    removeMenuItem("menu.wikipedia");
    removeMenuItem("menu.weather");
    // The RSS reader was removed from the app.
    removeMenuItem("menu.rss");
    // The listening statistics screen was removed from the app.
    removeMenuItem("menu.stats");
    boolean hadReddit = hasMenuItem(Configuration.MENU_REDDIT);
    boolean hadBluesky = hasMenuItem(Configuration.MENU_BLUESKY);
    boolean hadYoutube = hasMenuItem(Configuration.MENU_YOUTUBE);
    boolean hadDiscord = hasMenuItem(Configuration.MENU_DISCORD);
    boolean hadDiscofi = hasMenuItem(Configuration.MENU_DISCOFI);
    boolean hadOpenTTY = hasMenuItem(Configuration.MENU_OPENTTY);
    ensureDefaultItemsPresent();
    // On upgrades, slot Reddit in right after Pinterest without touching the rest
    // of the user's custom arrangement.
    if (!hadReddit) {
      insertAfterAnchor(Configuration.MENU_REDDIT, Configuration.MENU_PINTEREST);
    }
    // Bluesky follows Reddit on the first run after the update.
    if (!hadBluesky) {
      insertAfterAnchor(Configuration.MENU_BLUESKY, Configuration.MENU_REDDIT);
    }
    // YouTube follows Bluesky/Reddit on the first run after the update.
    if (!hadYoutube) {
      insertAfterAnchor(Configuration.MENU_YOUTUBE, hasMenuItem(Configuration.MENU_BLUESKY) ? Configuration.MENU_BLUESKY : Configuration.MENU_REDDIT);
    }
    // Discord follows GitHub on the first run after the update.
    if (!hadDiscord) {
      insertAfterAnchor(Configuration.MENU_DISCORD, Configuration.MENU_GITHUB);
    }
    // OpenTTY follows Discord on the first run after the update.
    if (!hadOpenTTY) {
      insertAfterAnchor(Configuration.MENU_OPENTTY, Configuration.MENU_DISCORD);
    }
    // Discofi sits next to the legacy Discord client without replacing it.
    if (!hadDiscofi) {
      insertAfterAnchor(Configuration.MENU_DISCOFI, Configuration.MENU_DISCORD);
    }
  }

  /**
   * Places {@code key} right after {@code anchorKey} by nudging the order of the
   * entries below the anchor down by one. Unlike a full renumbering this never
   * rebuilds the menu from scratch, so the user's own ordering is preserved.
   */
  private void insertAfterAnchor(String key, String anchorKey) {
    MenuItem inserted = null;
    MenuItem anchor = null;
    for (int i = 0; i < menuItems.size(); i++) {
      MenuItem item = (MenuItem) menuItems.elementAt(i);
      if (key.equals(item.key)) {
        inserted = item;
      } else if (anchorKey.equals(item.key)) {
        anchor = item;
      }
    }
    if (inserted == null || anchor == null) {
      return;
    }
    int anchorOrder = anchor.order;
    for (int i = 0; i < menuItems.size(); i++) {
      MenuItem item = (MenuItem) menuItems.elementAt(i);
      if (item != inserted && item.order > anchorOrder) {
        item.order++;
      }
    }
    inserted.order = anchorOrder + 1;
    saveMenuConfig();
  }

  private void removeMenuItem(String key) {
    boolean removed = false;
    for (int i = menuItems.size() - 1; i >= 0; i--) {
      if (key.equals(((MenuItem) menuItems.elementAt(i)).key)) {
        menuItems.removeElementAt(i);
        removed = true;
      }
    }
    if (removed) {
      saveMenuConfig();
    }
  }

  private void ensureDefaultItemsPresent() {
    JSONArray defaults = createDefaultMenuJSON();
    int maxOrder = 0;
    for (int i = 0; i < menuItems.size(); i++) {
      int order = ((MenuItem) menuItems.elementAt(i)).order;
      if (order > maxOrder) {
        maxOrder = order;
      }
    }
    boolean added = false;
    for (int i = 0; i < defaults.size(); i++) {
      String key = defaults.getObject(i).getString("key");
      if (!hasMenuItem(key)) {
        maxOrder++;
        menuItems.addElement(new MenuItem(key, maxOrder, true));
        added = true;
      }
    }
    if (added) {
      saveMenuConfig();
    }
  }

  private boolean hasMenuItem(String key) {
    for (int i = 0; i < menuItems.size(); i++) {
      if (key.equals(((MenuItem) menuItems.elementAt(i)).key)) {
        return true;
      }
    }
    return false;
  }

  private JSONArray createDefaultMenuJSON() {
    JSONArray defaultConfig = new JSONArray();
    defaultConfig.add(createMenuItem(Configuration.MENU_SEARCH, 1, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_FAVORITES, 2, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_DISCOVER_PLAYLISTS, 3, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_RECENT, 4, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_DOWNLOADS, 6, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_FILES, 7, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_EQUALIZER, 8, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_MPGRAM, 9, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_NOTES, 10, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_TASKS, 11, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_WATTPAD, 12, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_PINTEREST, 13, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_REDDIT, 14, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_BLUESKY, 15, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_YOUTUBE, 16, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_SETTINGS, 17, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_GITHUB, 18, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_DISCORD, 19, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_DISCOFI, 20, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_OPENTTY, 21, true));
    defaultConfig.add(createMenuItem(Configuration.MENU_ABOUT, 22, true));
    return defaultConfig;
  }

  private JSONObject createMenuItem(String key, int order, boolean enabled) {
    JSONObject item = new JSONObject();
    item.put("key", key);
    item.put("order", order);
    item.put("enabled", enabled);
    return item;
  }

  public void saveMenuConfig() {
    try {
      JSONArray config = new JSONArray();
      for (int i = 0; i < menuItems.size(); i++) {
        MenuItem item = (MenuItem) menuItems.elementAt(i);
        config.add(createMenuItem(item.key, item.order, item.enabled));
      }
      storage.save(config.toString());
    } catch (RecordStoreException e) {
    }
  }

  public void registerAction(String key, Runnable action) {
    if (key != null && action != null) {
      actions.put(key, action);
    }
  }

  public void executeAction(String key) {
    if (key == null) {
      return;
    }
    Runnable action = (Runnable) actions.get(key);
    if (action != null) {
      action.run();
    }
  }

  private MenuItem[] collectMenuItems(boolean enabledOnly) {
    Vector items = new Vector();
    for (int i = 0; i < menuItems.size(); i++) {
      MenuItem item = (MenuItem) menuItems.elementAt(i);
      if (!enabledOnly || item.enabled) {
        items.addElement(item);
      }
    }
    sortMenuItemsByOrder(items);
    MenuItem[] result = new MenuItem[items.size()];
    for (int i = 0; i < items.size(); i++) {
      result[i] = (MenuItem) items.elementAt(i);
    }
    return result;
  }

  public MenuItem[] getSortedMenuItems() {
    return collectMenuItems(true);
  }

  public void updateItemOrder(String key, int newOrder) {
    if (key == null) {
      return;
    }
    for (int i = 0; i < menuItems.size(); i++) {
      MenuItem item = (MenuItem) menuItems.elementAt(i);
      if (key.equals(item.key)) {
        item.order = newOrder;
        saveMenuConfig();
        return;
      }
    }
  }

  public void setItemEnabled(String key, boolean enabled) {
    if (key == null) {
      return;
    }
    for (int i = 0; i < menuItems.size(); i++) {
      MenuItem item = (MenuItem) menuItems.elementAt(i);
      if (key.equals(item.key)) {
        item.enabled = enabled;
        saveMenuConfig();
        return;
      }
    }
  }


  public MenuItem[] getAllMenuItems() {
    return collectMenuItems(false);
  }

  private static void sortMenuItemsByOrder(Vector items) {
    Utils.bubbleSort(
        items,
        new Utils.Comparator() {
          public boolean shouldSwap(Object a, Object b) {
            return ((MenuItem) a).order > ((MenuItem) b).order;
          }
        });
  }

  public void close() {
    if (storage != null) {
      storage.close();
    }
  }
}
