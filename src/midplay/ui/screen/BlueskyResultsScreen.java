package midplay.ui.screen;

import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import midplay.net.BlueskyApi;
import midplay.net.HttpTextOperation;
import midplay.store.BlueskyFavoritesManager;
import midplay.ui.BaseList;
import midplay.ui.Navigator;
import midplay.ui.Sharing;
import midplay.util.Lang;

public final class BlueskyResultsScreen extends BaseList {
  public static final int SOURCE_USERS = 0;
  public static final int SOURCE_POSTS = 1;
  public static final int SOURCE_AUTHOR = 2;
  public static final int SOURCE_TIMELINE = 3;

  private final int source;
  private final String sourceId;
  private final String sourceQuery;
  private final String sourceSort;
  private final Vector items;
  private String nextCursor;
  private boolean loadingMore;
  private HttpTextOperation activeOp;

  private final Command openCommand;
  private final Command saveCommand;
  private final Command shareCommand;
  private final Command profileCommand;

  public BlueskyResultsScreen(Navigator navigator, int source, String sourceId, String sourceQuery, String sourceSort, Vector items, String nextCursor) {
    super(titleFor(source, sourceId, sourceQuery), navigator);
    this.source = source;
    this.sourceId = sourceId == null ? "" : sourceId;
    this.sourceQuery = sourceQuery == null ? "" : sourceQuery;
    this.sourceSort = sourceSort == null ? "" : sourceSort;
    this.items = items == null ? new Vector() : items;
    this.nextCursor = nextCursor == null ? "" : nextCursor;
    openCommand = new Command(Lang.tr("action.open"), Command.OK, 1);
    saveCommand = new Command(Lang.tr("bluesky.save_post"), Command.ITEM, 2);
    shareCommand = new Command(Lang.tr("common.share"), Command.ITEM, 3);
    profileCommand = new Command(Lang.tr("bluesky.open_profile"), Command.ITEM, 4);
    addCommand(openCommand);
    addCommand(saveCommand);
    addCommand(shareCommand);
    addCommand(profileCommand);
    refresh();
  }

  private static String titleFor(int source, String sourceId, String sourceQuery) {
    if (source == SOURCE_USERS) return Lang.tr("bluesky.users") + ": " + sourceQuery;
    if (source == SOURCE_AUTHOR) return "@" + sourceId;
    if (source == SOURCE_TIMELINE) return Lang.tr("bluesky.timeline");
    return Lang.tr("bluesky.posts") + ": " + sourceQuery;
  }

  protected void populateItems() {
    for (int i = 0; i < items.size(); i++) {
      if (isUserSource()) {
        String[] p = (String[]) items.elementAt(i);
        append(BlueskyApi.profileLabel(p), null);
      } else {
        String[] p = (String[]) items.elementAt(i);
        append(BlueskyApi.postLabel(p), null);
      }
    }
    if (nextCursor.length() > 0) append(Lang.tr("action.load_more"), null);
  }

  protected void handleSelection() { openSelected(); }

  private boolean isUserSource() { return source == SOURCE_USERS; }
  private boolean isMoreIndex(int index) { return index == items.size() && nextCursor.length() > 0; }
  private String[] selectedPost() {
    int idx = getSelectedIndex(); if (idx < 0 || idx >= items.size() || isUserSource()) return null;
    return (String[]) items.elementAt(idx);
  }
  private String[] selectedProfile() {
    int idx = getSelectedIndex(); if (idx < 0 || idx >= items.size() || !isUserSource()) return null;
    return (String[]) items.elementAt(idx);
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == openCommand) {
      openSelected();
    } else if (c == saveCommand) {
      saveSelected();
    } else if (c == shareCommand) {
      shareSelected();
    } else if (c == profileCommand) {
      openSelectedProfile();
    }
  }

  private void openSelected() {
    int idx = getSelectedIndex(); if (idx < 0) return;
    if (isMoreIndex(idx)) { loadMore(); return; }
    if (isUserSource()) { String[] p = selectedProfile(); if (p!=null) navigator.forward(new BlueskyProfileScreen(navigator, p[BlueskyApi.PROFILE_HANDLE], false)); return; }
    String[] p = selectedPost(); if (p!=null) navigator.forward(new BlueskyPostScreen(navigator, p));
  }

  private void openSelectedProfile() {
    if (isUserSource()) { openSelected(); return; }
    String[] p = selectedPost(); if (p==null) return;
    navigator.forward(new BlueskyProfileScreen(navigator, p[BlueskyApi.POST_AUTHOR_HANDLE], false));
  }

  private void saveSelected() {
    String[] p = selectedPost(); if (p==null) { navigator.showAlert(Lang.tr("bluesky.select_post"), AlertType.WARNING); return; }
    int r = BlueskyFavoritesManager.getInstance().addPost(p);
    if (r == BlueskyFavoritesManager.SUCCESS) navigator.showAlert(Lang.tr("bluesky.saved"), AlertType.CONFIRMATION);
    else if (r == BlueskyFavoritesManager.ALREADY_EXISTS) navigator.showAlert(Lang.tr("pinterest.already_saved"), AlertType.INFO);
    else navigator.showAlert(Lang.tr("pinterest.favorites_save_failed"), AlertType.ERROR);
  }

  private void shareSelected() {
    if (isUserSource()) { String[] p = selectedProfile(); if (p!=null) Sharing.toMPGram(this, BlueskyApi.profileWebUrl(p)); return; }
    String[] p = selectedPost(); if (p==null) return;
    Sharing.toMPGram(this, BlueskyApi.postWebUrl(p));
  }

  private void loadMore() {
    if (loadingMore || nextCursor.length() == 0) return;
    loadingMore = true;
    final String url = nextUrl(nextCursor);
    if (activeOp != null) activeOp.stop();
    navigator.showLoadingAlert(Lang.tr("common.loading"), new Runnable(){ public void run(){ if (activeOp!=null) activeOp.stop(); loadingMore=false; }});
    activeOp = new HttpTextOperation(url, new HttpTextOperation.Listener() {
      public void onText(final String text) { navigator.callSerially(new Runnable(){ public void run(){
        loadingMore = false; String err = BlueskyApi.parseError(text); if (err.length()>0){ navigator.showAlert(err, AlertType.ERROR); return; }
        Vector more = isUserSource() ? BlueskyApi.parseProfiles(text) : BlueskyApi.parsePosts(text);
        for (int i=0;i<more.size();i++) items.addElement(more.elementAt(i));
        nextCursor = BlueskyApi.parseCursor(text);
        navigator.dismissAlert(); refresh();
      }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ loadingMore=false; navigator.showAlert(e==null?"error":e.getMessage(), AlertType.ERROR); }}); }
    });
    activeOp.start();
  }

  private String nextUrl(String cursor) {
    if (source == SOURCE_USERS) return BlueskyApi.searchUsersUrl(sourceQuery, cursor);
    if (source == SOURCE_AUTHOR) return BlueskyApi.authorFeedUrl(sourceId, cursor);
    if (source == SOURCE_TIMELINE) return BlueskyApi.timelineUrl(cursor);
    return BlueskyApi.searchPostsUrl(sourceQuery, cursor);
  }
}
