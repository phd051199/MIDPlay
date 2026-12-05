package midplay.ui.screen;

import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import midplay.net.BlueskyApi;
import midplay.store.BlueskyFavoritesManager;
import midplay.ui.BaseList;
import midplay.ui.Navigator;
import midplay.ui.Sharing;
import midplay.util.Lang;

public final class BlueskyFavoritesScreen extends BaseList {
  private final Command openCommand;
  private final Command removeCommand;
  private final Command clearCommand;
  private final Command shareCommand;
  private Vector items = new Vector();

  public BlueskyFavoritesScreen(Navigator navigator) {
    super(Lang.tr("bluesky.favorites"), navigator);
    openCommand = new Command(Lang.tr("action.open"), Command.OK, 1);
    removeCommand = new Command(Lang.tr("action.delete"), Command.ITEM, 2);
    shareCommand = new Command(Lang.tr("common.share"), Command.ITEM, 3);
    clearCommand = new Command(Lang.tr("action.clear"), Command.SCREEN, 4);
    addCommand(openCommand); addCommand(removeCommand); addCommand(shareCommand); addCommand(clearCommand);
    reload();
  }

  protected void onShow() { reload(); }

  private void reload() {
    items = BlueskyFavoritesManager.getInstance().getPosts();
    reload();
  }

  protected void populateItems() {
    if (items == null || items.size() == 0) {
      append(Lang.tr("favorites.empty"), null);
      return;
    }
    for (int i=0;i<items.size();i++) {
      String[] p = (String[]) items.elementAt(i);
      append(BlueskyApi.postLabel(p), null);
    }
  }

  protected void handleSelection() { openSelected(); }

  protected void handleCommand(Command c, Displayable d) {
    if (c == openCommand) {
      openSelected();
    } else if (c == removeCommand) {
      int idx = getSelectedIndex(); if (idx < 0 || idx >= items.size()) return;
      String[] p = (String[]) items.elementAt(idx);
      BlueskyFavoritesManager.getInstance().removePost(p[BlueskyApi.POST_URI]);
      reload();
    } else if (c == clearCommand) {
      BlueskyFavoritesManager.getInstance().clear();
      reload();
    } else if (c == shareCommand) {
      int idx = getSelectedIndex(); if (idx < 0 || idx >= items.size()) return;
      String[] p = (String[]) items.elementAt(idx);
      Sharing.toMPGram(this, BlueskyApi.postWebUrl(p));
    }
  }

  protected void handleSelection(int index) { openSelected(); }

  private void openSelected() {
    int idx = getSelectedIndex(); if (idx < 0 || idx >= items.size()) return;
    String[] p = (String[]) items.elementAt(idx);
    navigator.forward(new BlueskyPostScreen(navigator, p));
  }
}
