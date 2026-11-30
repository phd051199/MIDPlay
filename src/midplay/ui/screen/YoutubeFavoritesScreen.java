package midplay.ui.screen;

import java.util.Hashtable;
import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Image;
import midplay.net.YoutubeApi;
import midplay.net.YoutubeThumbnailOperation;
import midplay.store.Configuration;
import midplay.store.SettingsManager;
import midplay.store.YoutubeFavoritesManager;
import midplay.ui.BaseList;
import midplay.ui.Navigator;
import midplay.ui.Sharing;
import midplay.util.Lang;

/** Local saved YouTube videos, kept as a single flat list of online references. */
public final class YoutubeFavoritesScreen extends BaseList {
  private static final int MAX_THUMBNAILS = 20;

  private final Command openCommand;
  private final Command removeCommand;
  private final Command shareCommand;
  private final Command clearCommand;
  private final Hashtable thumbCache = new Hashtable();
  private Vector items = new Vector();
  private boolean thumbsInFlight;
  private int thumbToken;
  private YoutubeThumbnailOperation thumbOperation;

  public YoutubeFavoritesScreen(Navigator navigator) {
    super(Lang.tr("youtube.favorites"), navigator);
    openCommand = new Command(Lang.tr("youtube.open"), Command.SCREEN, 1);
    removeCommand = new Command(Lang.tr("youtube.remove"), Command.SCREEN, 2);
    shareCommand = new Command(Lang.tr("youtube.share"), Command.SCREEN, 3);
    clearCommand = new Command(Lang.tr("youtube.clear_all"), Command.SCREEN, 5);
    reload();
  }

  protected void showNotify() {
    super.showNotify();
    reload();
  }

  protected void hideNotify() {
    cancelThumbnails();
    super.hideNotify();
  }

  private void reload() {
    items = YoutubeFavoritesManager.getInstance().getVideos();
    refresh();
    updateCommands();
    loadThumbnails();
  }

  private void updateCommands() {
    boolean hasItems = items.size() > 0;
    setCommandVisible(openCommand, hasItems);
    setCommandVisible(removeCommand, hasItems);
    setCommandVisible(shareCommand, hasItems);
    setCommandVisible(clearCommand, hasItems);
  }

  private void setCommandVisible(Command command, boolean visible) {
    if (visible) {
      addCommand(command);
    } else {
      removeCommand(command);
    }
  }

  protected void populateItems() {
    if (items.size() == 0) {
      append(Lang.tr("youtube.favorites_empty"), null);
      return;
    }
    for (int i = 0; i < items.size(); i++) {
      String[] item = (String[]) items.elementAt(i);
      String url = item[YoutubeApi.VIDEO_THUMB];
      Image image = url == null || url.length() == 0 ? null : (Image) thumbCache.get(url);
      append(YoutubeApi.videoLabel(item), image);
    }
  }

  protected void handleSelection() {
    openSelected();
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == openCommand) {
      openSelected();
    } else if (c == removeCommand) {
      removeSelected();
    } else if (c == shareCommand) {
      shareSelected();
    } else if (c == clearCommand) {
      clearAll();
    }
  }

  private String[] selectedItem() {
    int index = getSelectedIndex();
    if (index < 0 || index >= items.size()) {
      return null;
    }
    return (String[]) items.elementAt(index);
  }

  private void openSelected() {
    String[] item = selectedItem();
    if (item != null) {
      navigator.forward(new YoutubeVideoScreen(navigator, item));
    }
  }

  private void removeSelected() {
    String[] item = selectedItem();
    if (item == null) {
      return;
    }
    YoutubeFavoritesManager.getInstance().removeVideo(item[YoutubeApi.VIDEO_ID]);
    reload();
    navigator.showAlert(Lang.tr("youtube.removed_saved"), AlertType.CONFIRMATION);
  }

  private void shareSelected() {
    String[] item = selectedItem();
    if (item == null) {
      return;
    }
    Sharing.toMPGram(
        this,
        item[YoutubeApi.VIDEO_TITLE]
            + "\n"
            + YoutubeApi.watchUrl(item[YoutubeApi.VIDEO_ID]));
  }

  private void clearAll() {
    if (items.size() == 0) {
      return;
    }
    navigator.showYesNoAlert(
        Lang.tr("youtube.clear_confirm"),
        new Runnable() {
          public void run() {
            YoutubeFavoritesManager.getInstance().clear();
            reload();
          }
        });
  }

  private void loadThumbnails() {
    if (thumbsInFlight
        || SettingsManager.getInstance().getCurrentThumbnails()
            == Configuration.THUMBNAILS_OFF) {
      return;
    }
    String[] urls = new String[items.size()];
    int count = 0;
    for (int i = 0; i < items.size() && count < MAX_THUMBNAILS; i++) {
      String[] item = (String[]) items.elementAt(i);
      String url = item[YoutubeApi.VIDEO_THUMB];
      if (url == null || url.length() == 0 || thumbCache.containsKey(url)) {
        continue;
      }
      urls[i] = url;
      count++;
    }
    if (count == 0) {
      return;
    }
    cancelThumbnails();
    final int token = ++thumbToken;
    thumbsInFlight = true;
    thumbOperation =
        new YoutubeThumbnailOperation(
            urls,
            36,
            new YoutubeThumbnailOperation.Listener() {
              public void onImage(final int index, final Image image) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        if (token != thumbToken || index < 0 || index >= items.size()) {
                          return;
                        }
                        String[] item = (String[]) items.elementAt(index);
                        String url = item[YoutubeApi.VIDEO_THUMB];
                        if (url != null && url.length() > 0) {
                          thumbCache.put(url, image);
                        }
                        if (index < size()) {
                          set(index, getString(index), image);
                        }
                      }
                    });
              }

              public void onDone() {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        if (token == thumbToken) {
                          thumbsInFlight = false;
                        }
                      }
                    });
              }

              public void onError(Exception e) {
                // A single failed thumbnail is ignored; the remaining images still load.
              }
            });
    thumbOperation.start();
  }

  private void cancelThumbnails() {
    if (thumbOperation != null) {
      thumbOperation.stop();
      thumbOperation = null;
    }
    thumbsInFlight = false;
    thumbToken++;
  }
}
