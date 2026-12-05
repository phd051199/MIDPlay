package midplay.ui.screen;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.TextField;
import javax.microedition.rms.RecordStoreException;
import midplay.store.Configuration;
import midplay.store.SettingsManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.ui.PlayerNavHelper;
import midplay.util.Lang;

public final class BlueskySettingsScreen extends BaseForm {
  private final SettingsManager settings = SettingsManager.getInstance();
  private final TextField apiUrlField;
  private final TextField imageProxyField;
  private final TextField postsField;
  private final TextField pathField;
  private final String savedApiUrl;
  private final String savedImageProxy;
  private final int savedPosts;
  private final String savedPath;

  public BlueskySettingsScreen(Navigator navigator) {
    super(Lang.tr("bluesky.settings_title"), navigator);
    savedApiUrl = settings.getBlueskyApiUrl();
    savedImageProxy = settings.getBlueskyImageProxy();
    savedPosts = settings.getBlueskyPostsPerPage();
    savedPath = settings.getBlueskyPath();

    apiUrlField = new TextField(Lang.tr("pinterest.settings_api_url"), savedApiUrl, 256, TextField.URL);
    append(apiUrlField);
    imageProxyField = new TextField(Lang.tr("pinterest.settings_image_proxy"), savedImageProxy, 256, TextField.URL);
    append(imageProxyField);
    postsField = new TextField(Lang.tr("reddit.settings_posts_per_page"), Integer.toString(savedPosts), 2, TextField.NUMERIC);
    append(postsField);
    pathField = new TextField(Lang.tr("pinterest.settings_path"), savedPath, 256, TextField.URL);
    append(pathField);
    addCommand(Commands.formSave());
    addCommand(Commands.playerNowPlaying());
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == Commands.formSave()) save();
    else if (c == Commands.playerNowPlaying()) PlayerNavHelper.showNowPlaying(navigator);
  }

  protected boolean onBackPressed() {
    if (!isDirty()) return false;
    navigator.showConfirmationAlert(Lang.tr("confirm.discard_changes"), new Runnable(){ public void run(){ navigator.back(); }}, null);
    return true;
  }

  private boolean isDirty() {
    return !savedApiUrl.equals(read(apiUrlField))
        || !savedImageProxy.equals(read(imageProxyField))
        || savedPosts != parsePosts()
        || !savedPath.equals(read(pathField));
  }

  private void save() {
    try {
      String api = read(apiUrlField); if (api.length()==0) api = Configuration.DEFAULT_BLUESKY_API_URL;
      String proxy = read(imageProxyField); if (proxy.length()==0) proxy = Configuration.DEFAULT_BLUESKY_IMAGE_PROXY;
      String path = read(pathField); if (path.length()==0) path = Configuration.DEFAULT_BLUESKY_PATH;
      settings.saveBlueskyApiUrl(api);
      settings.saveBlueskyImageProxy(proxy);
      settings.saveBlueskyPostsPerPage(parsePosts());
      settings.saveBlueskyPath(path);
      navigator.showAlert(Lang.tr("pinterest.settings_saved"), AlertType.CONFIRMATION);
      navigator.back();
    } catch (RecordStoreException e) {
      navigator.showAlert(Lang.tr("pinterest.settings_save_failed"), AlertType.ERROR);
    }
  }

  private int parsePosts() {
    try { return Integer.parseInt(read(postsField)); } catch (Exception e) { return savedPosts; }
  }
  private String read(TextField f) { String v = f.getString(); return v == null ? "" : v.trim(); }
}
