package midplay.ui.screen;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Choice;
import javax.microedition.lcdui.ChoiceGroup;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.TextField;
import midplay.net.BlueskyApi;
import midplay.net.HttpTextOperation;
import midplay.store.BlueskyAccountsManager;
import midplay.store.BlueskySearchHistoryManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.ui.PlayerNavHelper;
import midplay.util.Lang;

public final class BlueskyScreen extends BaseForm {
  private static final int TYPE_USERS = 0;
  private static final int TYPE_POSTS = 1;

  private final TextField queryField;
  private final ChoiceGroup searchTypeGroup;
  private final ChoiceGroup history;
  private final Command favoritesCommand;
  private final Command settingsCommand;
  private final Command accountsCommand;
  private final Command timelineCommand;
  private final Command postCommand;
  private final Command profileCommand;

  private String[] lastSearchResult;
  private HttpTextOperation activeOp;

  public BlueskyScreen(Navigator navigator) {
    super(Lang.tr("menu.bluesky"), navigator);
    queryField = new TextField(Lang.tr("search.field"), "", 80, TextField.ANY);
    append(queryField);

    searchTypeGroup = new ChoiceGroup(Lang.tr("search.type"), Choice.POPUP);
    searchTypeGroup.append(Lang.tr("bluesky.search.users"), null);
    searchTypeGroup.append(Lang.tr("bluesky.search.posts"), null);
    searchTypeGroup.setSelectedIndex(TYPE_POSTS, true);
    append(searchTypeGroup);

    history = new ChoiceGroup(Lang.tr("search.history"), Choice.EXCLUSIVE);
    append(history);
    refreshHistory();

    favoritesCommand = new Command(Lang.tr("bluesky.favorites"), Command.SCREEN, 2);
    settingsCommand = new Command(Lang.tr("menu.settings"), Command.SCREEN, 3);
    accountsCommand = new Command(Lang.tr("pinterest.accounts"), Command.SCREEN, 4);
    timelineCommand = new Command(Lang.tr("bluesky.timeline"), Command.SCREEN, 1);
    postCommand = new Command(Lang.tr("bluesky.post_action"), Command.SCREEN, 1);
    profileCommand = new Command(Lang.tr("bluesky.my_profile"), Command.SCREEN, 2);
    addCommand(Commands.ok());
    addCommand(favoritesCommand);
    addCommand(accountsCommand);
    addCommand(settingsCommand);
    addCommand(timelineCommand);
    addCommand(postCommand);
    addCommand(profileCommand);
    addCommand(Commands.playerNowPlaying());
  }

  protected void onShow() { refreshHistory(); }

  private void refreshHistory() {
    history.deleteAll();
    String[] entries = BlueskySearchHistoryManager.getInstance().getItems();
    if (entries.length == 0) {
      history.append(Lang.tr("search.history.empty"), null);
      return;
    }
    for (int i = 0; i < entries.length; i++) history.append(entries[i], null);
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == Commands.ok()) {
      String selected = selectedHistory();
      if (selected != null) { queryField.setString(selected); executeSearch(false); }
      else { executeSearch(false); }
    } else if (c == favoritesCommand) {
      navigator.forward(new BlueskyFavoritesScreen(navigator));
    } else if (c == settingsCommand) {
      navigator.forward(new BlueskySettingsScreen(navigator));
    } else if (c == accountsCommand) {
      navigator.forward(new BlueskyAccountsScreen(navigator));
    } else if (c == timelineCommand) {
      openTimeline();
    } else if (c == postCommand) {
      openComposer();
    } else if (c == profileCommand) {
      openMyProfile();
    } else if (c == Commands.playerNowPlaying()) {
      PlayerNavHelper.showNowPlaying(navigator);
    }
  }

  private void executeSearch(boolean fromRetry) {
    final String query = queryField.getString() == null ? "" : queryField.getString().trim();
    if (query.length() == 0) {
      navigator.showAlert(Lang.tr("search.alert.empty"), AlertType.WARNING);
      return;
    }
    final String[] req = new String[] {query, String.valueOf(searchTypeGroup.getSelectedIndex())};
    lastSearchResult = req;
    final String url = (searchTypeGroup.getSelectedIndex() == TYPE_USERS)
        ? BlueskyApi.searchUsersUrl(query, null)
        : BlueskyApi.searchPostsUrl(query, null);
    if (activeOp != null) activeOp.stop();
    navigator.showLoadingAlert(Lang.tr("common.loading"), new Runnable() { public void run() { if (activeOp != null) activeOp.stop(); } });
    activeOp = new HttpTextOperation(url, new HttpTextOperation.Listener() {
      public void onText(final String text) {
        navigator.callSerially(new Runnable() { public void run() {
          if (!sameRequest(req)) return;
          String err = BlueskyApi.parseError(text);
          if (err.length() > 0) { showLoadError(url, err); return; }
          BlueskySearchHistoryManager.getInstance().record(query);
          refreshHistory();
          navigator.dismissAlert();
          if (TYPE_USERS == Integer.parseInt(req[1])) {
            java.util.Vector items = BlueskyApi.parseProfiles(text);
            if (items.size() == 0) { showEmptyResult(); return; }
            navigator.forward(new BlueskyResultsScreen(navigator, BlueskyResultsScreen.SOURCE_USERS, query, query, "", items, BlueskyApi.parseCursor(text)));
          } else {
            java.util.Vector items = BlueskyApi.parsePosts(text);
            if (items.size() == 0) { showEmptyResult(); return; }
            navigator.forward(new BlueskyResultsScreen(navigator, BlueskyResultsScreen.SOURCE_POSTS, query, query, "", items, BlueskyApi.parseCursor(text)));
          }
        }});
      }
      public void onError(final Exception e) {
        navigator.callSerially(new Runnable() { public void run() { if (sameRequest(req)) showLoadError(url, e == null ? "error" : e.getMessage()); }});
      }
    });
    activeOp.start();
  }

  private void openTimeline() {
    if (!BlueskyApi.hasSession()) { navigator.showAlert(Lang.tr("bluesky.login_required"), AlertType.WARNING); return; }
    final String[] req = new String[] {"timeline"};
    lastSearchResult = req;
    final String url = BlueskyApi.timelineUrl(null);
    if (activeOp != null) activeOp.stop();
    navigator.showLoadingAlert(Lang.tr("common.loading"), new Runnable(){ public void run(){ if (activeOp!=null) activeOp.stop(); }});
    activeOp = new HttpTextOperation(url, new HttpTextOperation.Listener() {
      public void onText(final String text) { navigator.callSerially(new Runnable(){ public void run(){
        if (!sameRequest(req)) return; String err = BlueskyApi.parseError(text); if (err.length()>0){ showLoadError(url, err); return; }
        java.util.Vector items = BlueskyApi.parsePosts(text); navigator.dismissAlert();
        navigator.forward(new BlueskyResultsScreen(navigator, BlueskyResultsScreen.SOURCE_TIMELINE, "", "", "", items, BlueskyApi.parseCursor(text)));
      }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ if (sameRequest(req)) showLoadError(url, e==null?"error":e.getMessage()); }}); }
    });
    activeOp.start();
  }

  private void openMyProfile() {
    if (!BlueskyApi.hasSession()) { navigator.showAlert(Lang.tr("bluesky.login_required"), AlertType.WARNING); return; }
    String handle = BlueskyAccountsManager.getInstance().getActiveHandle();
    if (handle == null || handle.length() == 0) { navigator.showAlert(Lang.tr("bluesky.login_required"), AlertType.WARNING); return; }
    navigator.forward(new BlueskyProfileScreen(navigator, handle, true));
  }

  private void openComposer() {
    if (!BlueskyApi.hasSession()) { navigator.showAlert(Lang.tr("bluesky.login_required"), AlertType.WARNING); return; }
    navigator.forward(new BlueskyComposeScreen(navigator));
  }

  private String selectedHistory() {
    if (history.size() == 0) return null;
    int idx = history.getSelectedIndex(); if (idx < 0 || idx >= history.size()) return null;
    String value = history.getString(idx);
    if (value == null || value.equals(Lang.tr("search.history.empty"))) return null;
    return value;
  }
  private boolean sameRequest(String[] request) { return lastSearchResult == request; }
  private void showEmptyResult() { navigator.showAlert(Lang.tr("search.alert.no_results"), AlertType.INFO); }
  private void showLoadError(String url, String detail) {
    navigator.showAlert(Lang.tr("search.alert.load_failed") + " " + (detail==null?"":detail), AlertType.ERROR);
  }
}
