package midplay.ui.screen;

import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.ImageItem;
import javax.microedition.lcdui.StringItem;
import midplay.MIDPlay;
import midplay.net.BinaryImageLoadOperation;
import midplay.net.BlueskyApi;
import midplay.net.HttpTextOperation;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.ui.PlayerNavHelper;
import midplay.ui.Sharing;
import midplay.util.Lang;

public final class BlueskyProfileScreen extends BaseForm {
  private final String actor;
  private final boolean own;
  private final ImageItem avatar = new ImageItem(null, null, ImageItem.LAYOUT_CENTER, null);
  private final StringItem info = new StringItem(null, Lang.tr("common.loading"));
  private final Command postsCommand;
  private final Command editCommand;
  private final Command shareCommand;
  private final Command copyCommand;
  private final Command followCommand;
  private final Command unfollowCommand;
  private HttpTextOperation op;
  private BinaryImageLoadOperation imgOp;
  private String[] profile;

  public BlueskyProfileScreen(Navigator navigator, String actor, boolean own) {
    super("@" + (actor==null?"":actor), navigator);
    this.actor = actor == null ? "" : actor;
    this.own = own;
    postsCommand = new Command(Lang.tr("bluesky.posts"), Command.OK, 1);
    editCommand = new Command(Lang.tr("bluesky.edit_profile"), Command.SCREEN, 2);
    shareCommand = new Command(Lang.tr("common.share"), Command.ITEM, 3);
    copyCommand = new Command(Lang.tr("action.copy"), Command.ITEM, 4);
    followCommand = new Command(Lang.tr("pinterest.follow"), Command.SCREEN, 3);
    unfollowCommand = new Command(Lang.tr("pinterest.unfollow"), Command.SCREEN, 3);
    append(avatar); append(info);
    addCommand(postsCommand);
    if (own) addCommand(editCommand);
    else { addCommand(followCommand); addCommand(unfollowCommand); }
    addCommand(shareCommand); addCommand(copyCommand);
    addCommand(Commands.playerNowPlaying());
    load();
  }

  private void load() {
    final String url = BlueskyApi.profileUrl(actor);
    op = new HttpTextOperation(url, new HttpTextOperation.Listener() {
      public void onText(final String text) { navigator.callSerially(new Runnable(){ public void run(){
        String err = BlueskyApi.parseError(text); if (err.length()>0) { info.setText(err); return; }
        profile = BlueskyApi.parseProfile(text); if (profile == null) { info.setText(Lang.tr("pinterest.user_not_found")); return; }
        String name = profile[BlueskyApi.PROFILE_NAME]; if (name==null||name.length()==0) name = profile[BlueskyApi.PROFILE_HANDLE];
        info.setLabel(name);
        info.setText("@" + profile[BlueskyApi.PROFILE_HANDLE] + "\n" + profile[BlueskyApi.PROFILE_DESC]
          + "\n" + Lang.tr("pinterest.followers") + ": " + profile[BlueskyApi.PROFILE_FOLLOWERS]
          + "  " + Lang.tr("pinterest.following") + ": " + profile[BlueskyApi.PROFILE_FOLLOWING]
          + "\n" + Lang.tr("bluesky.posts") + ": " + profile[BlueskyApi.PROFILE_POSTS]);
        loadAvatar(profile[BlueskyApi.PROFILE_AVATAR]);
      }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ info.setText(e==null?"error":e.getMessage()); }}); }
    });
    op.start();
  }

  private void loadAvatar(String src) {
    if (src == null || src.length()==0) return;
    imgOp = new BinaryImageLoadOperation(BlueskyApi.imageUrl(src), new BinaryImageLoadOperation.Listener() {
      public void onImageLoaded(final Image image) { navigator.callSerially(new Runnable(){ public void run(){ avatar.setImage(image); }}); }
      public void onImageLoadError(Exception e) {}
    });
    imgOp.start();
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == postsCommand) {
      openPosts();
    } else if (c == editCommand) {
      if (profile != null) navigator.forward(new BlueskyEditProfileScreen(navigator, profile[BlueskyApi.PROFILE_NAME], profile[BlueskyApi.PROFILE_DESC]));
    } else if (c == shareCommand) {
      if (profile != null) Sharing.toMPGram(this, BlueskyApi.profileWebUrl(profile));
    } else if (c == copyCommand) {
      if (profile != null) { navigator.showAlert(BlueskyApi.profileWebUrl(profile), AlertType.INFO); }
    } else if (c == followCommand) {
      doFollow();
    } else if (c == unfollowCommand) {
      doUnfollow();
    } else if (c == Commands.playerNowPlaying()) {
      PlayerNavHelper.showNowPlaying(navigator);
    }
  }

  private void openPosts() {
    final String handle = (profile != null) ? profile[BlueskyApi.PROFILE_HANDLE] : actor;
    final String url = BlueskyApi.authorFeedUrl(handle, null);
    navigator.showLoadingAlert(Lang.tr("common.loading"), new Runnable(){ public void run(){} });
    final HttpTextOperation lop = new HttpTextOperation(url, new HttpTextOperation.Listener() {
      public void onText(final String text) { navigator.callSerially(new Runnable(){ public void run(){
        String err = BlueskyApi.parseError(text); if (err.length()>0) { navigator.showAlert(err, AlertType.ERROR); return; }
        Vector items = BlueskyApi.parsePosts(text); navigator.dismissAlert();
        navigator.forward(new BlueskyResultsScreen(navigator, BlueskyResultsScreen.SOURCE_AUTHOR, handle, handle, "", items, BlueskyApi.parseCursor(text)));
      }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ navigator.showAlert(e==null?"error":e.getMessage(), AlertType.ERROR); }}); }
    });
    lop.start();
  }

  private void doFollow() {
    if (!BlueskyApi.hasSession() || profile == null) { navigator.showAlert(Lang.tr("bluesky.login_required"), AlertType.WARNING); return; }
    final String url = BlueskyApi.followUrl(profile[BlueskyApi.PROFILE_DID]);
    runAction(url, Lang.tr("pinterest.followed"));
  }
  private void doUnfollow() {
    if (!BlueskyApi.hasSession() || profile == null) { navigator.showAlert(Lang.tr("bluesky.login_required"), AlertType.WARNING); return; }
    String fu = profile[BlueskyApi.PROFILE_FOLLOW_URI];
    if (fu == null || fu.length() == 0) { navigator.showAlert(Lang.tr("pinterest.not_following"), AlertType.INFO); return; }
    final String url = BlueskyApi.unfollowUrl(fu);
    runAction(url, Lang.tr("pinterest.unfollowed"));
  }
  private void runAction(final String url, final String okMsg) {
    navigator.showLoadingAlert(Lang.tr("common.loading"), null);
    HttpTextOperation aop = new HttpTextOperation(url, new HttpTextOperation.Listener() {
      public void onText(final String text) { navigator.callSerially(new Runnable(){ public void run(){
        String err = BlueskyApi.parseError(text); if (err.length()>0) { navigator.showAlert(err, AlertType.ERROR); return; }
        navigator.dismissAlert(); navigator.showAlert(okMsg, AlertType.CONFIRMATION);
      }}); }
      public void onError(final Exception e) { navigator.callSerially(new Runnable(){ public void run(){ navigator.showAlert(e==null?"error":e.getMessage(), AlertType.ERROR); }}); }
    });
    aop.start();
  }
}
