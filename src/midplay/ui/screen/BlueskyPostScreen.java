package midplay.ui.screen;

import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.ImageItem;
import javax.microedition.lcdui.StringItem;
import midplay.net.BinaryImageLoadOperation;
import midplay.net.BlueskyApi;
import midplay.net.HttpTextOperation;
import midplay.net.BlueskyImageDownloadOperation;
import midplay.store.BlueskyFavoritesManager;
import midplay.store.SettingsManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.ui.PlayerNavHelper;
import midplay.ui.Sharing;
import midplay.util.Lang;
import midplay.util.Utils;

public final class BlueskyPostScreen extends BaseForm {
  private final String[] post;
  private final ImageItem imageItem = new ImageItem(null, null, ImageItem.LAYOUT_CENTER, null);
  private final StringItem content = new StringItem(null, "");
  private final Command profileCommand;
  private final Command likeCommand;
  private final Command repostCommand;
  private final Command saveCommand;
  private final Command shareCommand;
  private final Command downloadCommand;
  private final Command copyCommand;
  private final Command deleteCommand;
  private final Command openImageCommand;
  private BinaryImageLoadOperation imageOp;
  private HttpTextOperation actionOp;

  public BlueskyPostScreen(Navigator navigator, String[] post) {
    super(Lang.tr("bluesky.post_title"), navigator);
    this.post = post;
    profileCommand = new Command(Lang.tr("bluesky.open_profile"), Command.SCREEN, 2);
    likeCommand = new Command(Lang.tr("bluesky.like"), Command.SCREEN, 3);
    repostCommand = new Command(Lang.tr("bluesky.repost"), Command.SCREEN, 4);
    saveCommand = new Command(Lang.tr("bluesky.save_post"), Command.ITEM, 5);
    shareCommand = new Command(Lang.tr("common.share"), Command.ITEM, 6);
    downloadCommand = new Command(Lang.tr("pinterest.download_photo"), Command.ITEM, 7);
    copyCommand = new Command(Lang.tr("action.copy"), Command.ITEM, 8);
    deleteCommand = new Command(Lang.tr("action.delete"), Command.ITEM, 9);
    openImageCommand = new Command(Lang.tr("pinterest.view_image"), Command.ITEM, 10);
    append(imageItem);
    append(content);
    addCommand(profileCommand);
    addCommand(likeCommand);
    addCommand(repostCommand);
    addCommand(saveCommand);
    addCommand(shareCommand);
    addCommand(copyCommand);
    addCommand(Commands.playerNowPlaying());
    render();
    loadImage();
  }

  private void render() {
    String text = post[BlueskyApi.POST_TEXT];
    String meta = "@" + post[BlueskyApi.POST_AUTHOR_HANDLE] + "  " + post[BlueskyApi.POST_DATE]
        + "\n" + Lang.tr("bluesky.likes") + ": " + post[BlueskyApi.POST_LIKES]
        + "  " + Lang.tr("bluesky.reposts") + ": " + post[BlueskyApi.POST_REPOSTS]
        + "  " + Lang.tr("bluesky.replies") + ": " + post[BlueskyApi.POST_REPLIES];
    content.setText((text == null ? "" : text) + "\n\n" + meta);
    boolean hasImage = post[BlueskyApi.POST_IMAGE] != null && post[BlueskyApi.POST_IMAGE].length() > 0;
    if (hasImage) { addCommand(downloadCommand); addCommand(openImageCommand); }
    // show delete only for own posts by comparing active handle
    String me = midplay.store.BlueskyAccountsManager.getInstance().getActiveHandle();
    if (me != null && me.length() > 0 && me.equals(post[BlueskyApi.POST_AUTHOR_HANDLE])) addCommand(deleteCommand);
  }

  private void loadImage() {
    final String src = post[BlueskyApi.POST_IMAGE];
    if (src == null || src.length() == 0) { imageItem.setLabel(Lang.tr("pinterest.no_image")); return; }
    imageOp = new BinaryImageLoadOperation(BlueskyApi.imageUrl(src), new BinaryImageLoadOperation.Listener() {
      public void onImageLoaded(final Image image) {
        navigator.callSerially(new Runnable(){ public void run(){ imageItem.setImage(image); imageItem.setLabel(null); }});
      }
      public void onImageLoadError(Exception e) { navigator.callSerially(new Runnable(){ public void run(){ imageItem.setLabel(Lang.tr("pinterest.no_image")); }}); }
    });
    imageOp.start();
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == profileCommand) {
      navigator.forward(new BlueskyProfileScreen(navigator, post[BlueskyApi.POST_AUTHOR_HANDLE], false));
    } else if (c == likeCommand) {
      doLike();
    } else if (c == repostCommand) {
      doRepost();
    } else if (c == saveCommand) {
      int r = BlueskyFavoritesManager.getInstance().addPost(post);
      if (r == BlueskyFavoritesManager.SUCCESS) navigator.showAlert(Lang.tr("bluesky.saved"), AlertType.CONFIRMATION);
      else if (r == BlueskyFavoritesManager.ALREADY_EXISTS) navigator.showAlert(Lang.tr("pinterest.already_saved"), AlertType.INFO);
      else navigator.showAlert(Lang.tr("pinterest.favorites_save_failed"), AlertType.ERROR);
    } else if (c == shareCommand) {
      Sharing.toMPGram(this, BlueskyApi.postWebUrl(post));
    } else if (c == downloadCommand) {
      downloadImage();
    } else if (c == copyCommand) {
      // no clipboard API in J2ME; share/copy fallback: show URL
      navigator.showAlert(BlueskyApi.postWebUrl(post), AlertType.INFO);
    } else if (c == deleteCommand) {
      doDelete();
    } else if (c == openImageCommand) {
      final String src = post[BlueskyApi.POST_IMAGE_FULL].length() > 0 ? post[BlueskyApi.POST_IMAGE_FULL] : post[BlueskyApi.POST_IMAGE];
      if (src.length() > 0) navigator.forward(new PinterestImageViewer(navigator, Lang.tr("pinterest.pin"), BlueskyApi.imageUrl(src)));
    } else if (c == Commands.playerNowPlaying()) {
      PlayerNavHelper.showNowPlaying(navigator);
    }
  }

  private void doLike() {
    if (!BlueskyApi.hasSession()) { navigator.showAlert(Lang.tr("bluesky.login_required"), AlertType.WARNING); return; }
    final boolean unlike = post[BlueskyApi.POST_MY_LIKE] != null && post[BlueskyApi.POST_MY_LIKE].length() > 0;
    final String url = unlike ? BlueskyApi.unlikeUrl(post[BlueskyApi.POST_MY_LIKE]) : BlueskyApi.likeUrl(post[BlueskyApi.POST_URI], post[BlueskyApi.POST_CID]);
    runAction(url, unlike ? Lang.tr("bluesky.unliked") : Lang.tr("bluesky.liked"), new Runnable(){ public void run(){ if (unlike) post[BlueskyApi.POST_MY_LIKE] = ""; } });
  }
  private void doRepost() {
    if (!BlueskyApi.hasSession()) { navigator.showAlert(Lang.tr("bluesky.login_required"), AlertType.WARNING); return; }
    final boolean undo = post[BlueskyApi.POST_MY_REPOST] != null && post[BlueskyApi.POST_MY_REPOST].length() > 0;
    final String url = undo ? BlueskyApi.unrepostUrl(post[BlueskyApi.POST_MY_REPOST]) : BlueskyApi.repostUrl(post[BlueskyApi.POST_URI], post[BlueskyApi.POST_CID]);
    runAction(url, undo ? Lang.tr("bluesky.unreposted") : Lang.tr("bluesky.reposted"), null);
  }
  private void doDelete() {
    if (!BlueskyApi.hasSession()) return;
    final String url = BlueskyApi.deletePostUrl();
    final String body = BlueskyApi.deletePostBody(post[BlueskyApi.POST_URI]);
    runAction(url, body, Lang.tr("bluesky.deleted"), new Runnable(){ public void run(){ navigator.back(); }});
  }
  private void runAction(final String url, final String okMsg, final Runnable after) { runAction(url, null, okMsg, after); }
  private void runAction(final String url, final String body, final String okMsg, final Runnable after) {
    if (actionOp != null) actionOp.stop();
    navigator.showLoadingAlert(Lang.tr("common.loading"), new Runnable(){ public void run(){ if (actionOp!=null) actionOp.stop(); }});
    HttpTextOperation.Listener l = new HttpTextOperation.Listener() {
      public void onText(final String text) { navigator.callSerially(new Runnable(){ public void run(){
        String err = BlueskyApi.parseError(text);
        if (err.length()>0) { navigator.showAlert(err, AlertType.ERROR); return; }
        // for like, capture uri
        String likeUri = BlueskyApi.parseToken(text); // not token; parse manually
        try { cc.nnproject.json.JSONObject o = cc.nnproject.json.JSON.getObject(text); String u=o.getString("uri",""); if (u!=null && u.indexOf("app.bsky.feed.like")>=0) post[BlueskyApi.POST_MY_LIKE]=u; if (u!=null && u.indexOf("app.bsky.feed.repost")>=0) post[BlueskyApi.POST_MY_REPOST]=u; } catch(Exception e){}
        navigator.dismissAlert();
        navigator.showAlert(okMsg, AlertType.CONFIRMATION);
        if (after != null) after.run();
      }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ navigator.showAlert(e==null?"error":e.getMessage(), AlertType.ERROR); }}); }
    };
    actionOp = (body == null) ? new HttpTextOperation(url, l) : new HttpTextOperation(url, body, l);
    actionOp.start();
  }

  private void downloadImage() {
    final String src = post[BlueskyApi.POST_IMAGE_FULL].length() > 0 ? post[BlueskyApi.POST_IMAGE_FULL] : post[BlueskyApi.POST_IMAGE];
    if (src == null || src.length() == 0) return;
    final String name = "bsky-" + post[BlueskyApi.POST_RKEY] + ".jpg";
    navigator.showLoadingAlert(Lang.tr("common.loading"), null);
    BlueskyImageDownloadOperation op = new BlueskyImageDownloadOperation(BlueskyApi.imageUrl(src), name, new BlueskyImageDownloadOperation.Listener() {
      public void onDownloaded(final String path) { navigator.callSerially(new Runnable(){ public void run(){ navigator.dismissAlert(); navigator.showAlert(path, AlertType.CONFIRMATION); }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ navigator.showAlert(e==null?"error":e.getMessage(), AlertType.ERROR); }}); }
    });
    op.start();
  }
}
