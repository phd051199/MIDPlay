package midplay.ui.screen;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Choice;
import javax.microedition.lcdui.ChoiceGroup;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.TextField;
import midplay.net.YoutubeApi;
import midplay.store.YoutubeSearchHistoryManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.ui.PlayerNavHelper;
import midplay.ui.YoutubeLinks;
import midplay.util.Lang;

/**
 * YouTube start screen: search S60Tube and reach local favorites. Search terms are kept in the same
 * privacy-aware history store used by the other web clients.
 */
public final class YoutubeScreen extends BaseForm {
  private final TextField queryField;
  private final ChoiceGroup history;
  private final Command favoritesCommand;
  private final Command testVideoCommand;
  private final Command useHistory;
  private final Command clearHistory;

  public YoutubeScreen(Navigator navigator) {
    super(Lang.tr("youtube.title"), navigator);
    queryField = new TextField(Lang.tr("youtube.search_field"), "", 120, TextField.ANY);
    append(queryField);
    history =
        new ChoiceGroup(
            Lang.tr("open_uri.history"),
            Choice.POPUP,
            YoutubeSearchHistoryManager.getInstance().getItems(),
            null);
    append(history);
    favoritesCommand = new Command(Lang.tr("youtube.favorites"), Command.SCREEN, 4);
    testVideoCommand = new Command(Lang.tr("youtube.test_video"), Command.SCREEN, 5);
    useHistory = new Command(Lang.tr("open_uri.use"), Command.SCREEN, 6);
    clearHistory = new Command(Lang.tr("open_uri.clear"), Command.SCREEN, 7);
    addCommand(Commands.ok());
    addCommand(favoritesCommand);
    addCommand(testVideoCommand);
    addCommand(useHistory);
    addCommand(clearHistory);
    addCommand(Commands.playerNowPlaying());
  }

  protected void showNotify() {
    refreshHistory();
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == Commands.playerNowPlaying()) {
      PlayerNavHelper.showNowPlaying(navigator);
    } else if (c == Commands.ok()) {
      search();
    } else if (c == favoritesCommand) {
      navigator.forward(new YoutubeFavoritesScreen(navigator));
    } else if (c == testVideoCommand) {
      navigator.forward(
          new VideoPlayerCanvas(
              Lang.tr("youtube.test_video"), YoutubeApi.demoVideoStreamUrl(), navigator));
    } else if (c == useHistory) {
      useSelectedHistory();
    } else if (c == clearHistory) {
      navigator.confirmClearHistory(
          Lang.tr("menu.youtube"),
          new Runnable() {
            public void run() {
              YoutubeSearchHistoryManager.getInstance().clear();
              refreshHistory();
            }
          });
    }
  }

  private void useSelectedHistory() {
    int selected = history.getSelectedIndex();
    if (selected >= 0 && selected < history.size()) {
      queryField.setString(history.getString(selected));
    }
  }

  private void refreshHistory() {
    history.deleteAll();
    String[] items = YoutubeSearchHistoryManager.getInstance().getItems();
    for (int i = 0; i < items.length; i++) {
      history.append(items[i], null);
    }
  }

  private void search() {
    String query = queryField.getString().trim();
    if (query.length() == 0) {
      navigator.showAlert(Lang.tr("search.error.empty_keyword"), AlertType.ERROR);
      return;
    }
    if (YoutubeApi.isYoutube(query)) {
      YoutubeLinks.open(navigator, query);
      return;
    }
    YoutubeResultsScreen.open(navigator, query);
  }
}
