package midplay.ui.screen;

import java.util.Hashtable;
import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Image;
import midplay.MIDPlay;
import midplay.net.HttpTextOperation;
import midplay.net.YoutubeApi;
import midplay.net.YoutubeThumbnailOperation;
import midplay.store.Configuration;
import midplay.store.SettingsManager;
import midplay.store.YoutubeFavoritesManager;
import midplay.store.YoutubeSearchHistoryManager;
import midplay.ui.BaseList;
import midplay.ui.Navigator;
import midplay.ui.Sharing;
import midplay.util.Lang;

/**
 * Paginated list of S60Tube search results. Each row opens the video detail screen, where the audio
 * can be played, downloaded or saved locally.
 */
public final class YoutubeResultsScreen extends BaseList {
  private static final int MAX_THUMBNAILS = 20;

  private final String query;
  private final boolean api;
  private int page;
  private final Vector items = new Vector();
  private final Hashtable ids = new Hashtable();
  private final Hashtable thumbCache = new Hashtable();
  private final Hashtable seenUrls = new Hashtable();
  private final Command moreCommand;
  private final Command saveCommand;
  private final Command shareCommand;
  private String nextPageUrl;
  private boolean hasMore;
  private boolean loading;
  private boolean thumbsInFlight;
  private int thumbToken;
  private YoutubeThumbnailOperation thumbOperation;

  public YoutubeResultsScreen(
      Navigator navigator,
      String query,
      String title,
      Vector found,
      String nextPageUrl,
      String currentPageUrl,
      boolean api,
      int page) {
    super(title, navigator);
    this.api = api;
    this.page = page;
    this.query = query == null ? "" : query;
    this.nextPageUrl = nextPageUrl == null ? "" : nextPageUrl;
    this.hasMore = this.nextPageUrl.length() > 0;
    if (currentPageUrl != null && currentPageUrl.length() > 0) {
      seenUrls.put(currentPageUrl, currentPageUrl);
    }
    moreCommand = new Command(Lang.tr("youtube.more"), Command.SCREEN, 1);
    saveCommand = new Command(Lang.tr("youtube.save"), Command.SCREEN, 2);
    shareCommand = new Command(Lang.tr("youtube.share"), Command.SCREEN, 3);
    if (found != null) {
      for (int i = 0; i < found.size(); i++) {
        String[] item = (String[]) found.elementAt(i);
        String id = item[YoutubeApi.VIDEO_ID];
        if (id.length() == 0 || ids.containsKey(id)) {
          continue;
        }
        ids.put(id, id);
        items.addElement(item);
      }
    }
    if (items.size() > 0) {
      addCommand(saveCommand);
      addCommand(shareCommand);
    }
    if (hasMore) {
      addCommand(moreCommand);
    }
    refresh();
    loadThumbnails();
  }

  /** Loads the first result page and opens a new screen when videos were found. */
  public static void open(final Navigator navigator, String query) {
    final String term = query == null ? "" : query.trim();
    if (term.length() == 0) {
      navigator.showAlert(Lang.tr("search.error.empty_keyword"), AlertType.ERROR);
      return;
    }
    navigator.showLoadingAlert(Lang.tr("youtube.loading"));
    MIDPlay.startOperation(
        new HttpTextOperation(
            YoutubeApi.searchUrl(term),
            new HttpTextOperation.Listener() {
              public void onText(final String response) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        Vector found = YoutubeApi.parseVideos(response);
                        if (found.size() == 0) {
                          openHtml(navigator, term);
                          return;
                        }
                        YoutubeSearchHistoryManager.getInstance().record(term);
                        navigator.forward(
                            new YoutubeResultsScreen(
                                navigator,
                                term,
                                Lang.tr("youtube.results", term),
                                found,
                                YoutubeApi.searchUrl(term, 2),
                                YoutubeApi.searchUrl(term),
                                true,
                                2));
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        openHtml(navigator, term);
                      }
                    });
              }
            }));
  }

  /** HTML fallback used when the JSON search endpoint cannot be reached. */
  private static void openHtml(final Navigator navigator, final String term) {
    final String url = YoutubeApi.searchHtmlUrl(term);
    navigator.showLoadingAlert(Lang.tr("youtube.loading"));
    MIDPlay.startOperation(
        new HttpTextOperation(
            url,
            new HttpTextOperation.Listener() {
              public void onText(final String response) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        Vector found = YoutubeApi.parseVideos(response);
                        if (found.size() == 0) {
                          navigator.showAlert(Lang.tr("youtube.empty"), AlertType.INFO);
                          return;
                        }
                        YoutubeSearchHistoryManager.getInstance().record(term);
                        navigator.forward(
                            new YoutubeResultsScreen(
                                navigator,
                                term,
                                Lang.tr("youtube.results", term),
                                found,
                                YoutubeApi.parseNextPageUrl(response),
                                url,
                                false,
                                1));
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        navigator.showAlert(e.toString(), AlertType.ERROR);
                      }
                    });
              }
            }));
  }

  protected void populateItems() {
    for (int i = 0; i < items.size(); i++) {
      String[] item = (String[]) items.elementAt(i);
      String url = item[YoutubeApi.VIDEO_THUMB];
      Image image = url == null || url.length() == 0 ? null : (Image) thumbCache.get(url);
      append(YoutubeApi.videoLabel(item), image);
    }
  }

  protected void handleSelection() {
    int index = getSelectedIndex();
    if (index < 0 || index >= items.size() || loading) {
      return;
    }
    String[] item = (String[]) items.elementAt(index);
    navigator.forward(new YoutubeVideoScreen(navigator, item));
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == moreCommand) {
      loadMore();
    } else if (c == saveCommand) {
      saveSelected();
    } else if (c == shareCommand) {
      shareSelected();
    }
  }

  private String[] selectedItem() {
    int index = getSelectedIndex();
    if (index < 0 || index >= items.size()) {
      return null;
    }
    return (String[]) items.elementAt(index);
  }

  private void saveSelected() {
    String[] item = selectedItem();
    if (item == null) {
      return;
    }
    int result = YoutubeFavoritesManager.getInstance().saveVideo(item);
    if (result == YoutubeFavoritesManager.ALREADY_EXISTS) {
      navigator.showAlert(Lang.tr("youtube.already_saved"), AlertType.INFO);
    } else if (result == YoutubeFavoritesManager.SUCCESS) {
      navigator.showAlert(Lang.tr("youtube.saved"), AlertType.CONFIRMATION);
    } else {
      navigator.showAlert(Lang.tr("youtube.save_error"), AlertType.ERROR);
    }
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

  private void loadMore() {
    if (loading || !hasMore || nextPageUrl.length() == 0) {
      return;
    }
    final String url = nextPageUrl;
    seenUrls.put(url, url);
    loading = true;
    navigator.showLoadingAlert(
        Lang.tr("status.loading"),
        new Runnable() {
          public void run() {
            loading = false;
          }
        });
    MIDPlay.startOperation(
        new HttpTextOperation(
            url,
            new HttpTextOperation.Listener() {
              public void onText(final String response) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loading = false;
                        navigator.dismissAlert();
                        appendMore(response, url);
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loading = false;
                        navigator.showAlert(e.toString(), AlertType.ERROR);
                      }
                    });
              }
            }));
  }

  private void appendMore(String response, String requestedUrl) {
    Vector more = YoutubeApi.parseVideos(response);
    int added = 0;
    for (int i = 0; i < more.size(); i++) {
      String[] item = (String[]) more.elementAt(i);
      String id = item[YoutubeApi.VIDEO_ID];
      if (id.length() == 0 || ids.containsKey(id)) {
        continue;
      }
      ids.put(id, id);
      items.addElement(item);
      added++;
    }
    boolean end;
    if (api) {
      // The JSON endpoint pages through the page parameter; a page with only repeated videos
      // marks the end of the list.
      end = added == 0;
      if (end) {
        nextPageUrl = "";
      } else {
        nextPageUrl = YoutubeApi.searchUrl(query, page);
        page++;
        seenUrls.put(nextPageUrl, nextPageUrl);
      }
    } else {
      String newNext = YoutubeApi.parseNextPageUrl(response);
      end =
          newNext.length() == 0
              || added == 0
              || newNext.equals(requestedUrl)
              || seenUrls.containsKey(newNext);
      nextPageUrl = end ? "" : newNext;
    }
    if (end) {
      hasMore = false;
      removeCommand(moreCommand);
    }
    if (added > 0) {
      refresh();
      loadThumbnails();
    }
    if (end) {
      navigator.showAlert(Lang.tr("youtube.end"), AlertType.INFO);
    }
  }

  protected void showNotify() {
    super.showNotify();
    loadThumbnails();
  }

  protected void hideNotify() {
    cancelThumbnails();
    super.hideNotify();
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
                // One failed thumbnail is ignored; the remaining images still load.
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
