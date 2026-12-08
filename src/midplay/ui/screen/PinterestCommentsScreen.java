package midplay.ui.screen;

import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import midplay.MIDPlay;
import midplay.net.HttpTextOperation;
import midplay.net.PinterestApi;
import midplay.ui.BaseList;
import midplay.ui.Navigator;
import midplay.util.Lang;

/** Comments for a Pinterest pin (logged-in actions supported when session exists). */
public final class PinterestCommentsScreen extends BaseList {
  private final String pinId;
  private final String aggregatedId;
  private final Vector items = new Vector();
  private final Command moreCommand;
  private final Command commentCommand;
  private final Command likeCommand;
  private final Command replyCommand;
  private String bookmark = "";
  private boolean hasMore = false;
  private boolean loading = false;

  public PinterestCommentsScreen(Navigator navigator, String pinId, String aggregatedId, String title) {
    super(title == null || title.length() == 0 ? Lang.tr("pinterest.comments_title") : title, navigator);
    this.pinId = pinId == null ? "" : pinId;
    this.aggregatedId = aggregatedId == null ? "" : aggregatedId;
    moreCommand = new Command(Lang.tr("pinterest.more"), Command.SCREEN, 1);
    commentCommand = new Command(Lang.tr("pinterest.comment_action"), Command.SCREEN, 2);
    likeCommand = new Command(Lang.tr("pinterest.like_comment"), Command.SCREEN, 3);
    replyCommand = new Command(Lang.tr("pinterest.reply_comment"), Command.SCREEN, 4);
    if (this.pinId.length() > 0) addCommand(commentCommand);
    refresh();
    load("");
  }

  protected void populateItems() {
    for (int i = 0; i < items.size(); i++) {
      append(PinterestApi.commentLabel((String[]) items.elementAt(i)), null);
    }
    if (items.size() == 0 && !loading) {
      append(Lang.tr("pinterest.no_comments"), null);
    }
  }

  protected void handleSelection() {
    int index = getSelectedIndex();
    if (index < 0 || index >= items.size()) return;
    String[] c = (String[]) items.elementAt(index);
    String text = c[PinterestApi.COMMENT_TEXT];
    String name = c[PinterestApi.COMMENT_NAME];
    if (name == null || name.length() == 0) name = c[PinterestApi.COMMENT_USER];
    navigator.showAlert(name + ":\n" + text, AlertType.INFO);
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == moreCommand) {
      load(bookmark);
    } else if (c == commentCommand) {
      promptComment("");
    } else if (c == likeCommand) {
      toggleLikeSelected();
    } else if (c == replyCommand) {
      replySelected();
    }
  }

  private void load(final String bm) {
    if (loading) return;
    loading = true;
    navigator.showLoadingAlert(Lang.tr("pinterest.loading"), new Runnable() { public void run() { loading = false; } });
    MIDPlay.startOperation(new HttpTextOperation(
        PinterestApi.commentsUrl(pinId, aggregatedId, bm),
        new HttpTextOperation.Listener() {
          public void onText(final String text) {
            navigator.callSerially(new Runnable() { public void run() {
              loading = false;
              String error = PinterestApi.parseError(text);
              if (error.length() > 0) {
                navigator.dismissAlert();
                navigator.showAlert(error, AlertType.ERROR);
                return;
              }
              if (bm == null || bm.length() == 0) items.removeAllElements();
              Vector page = PinterestApi.parseComments(text);
              for (int i = 0; i < page.size(); i++) items.addElement(page.elementAt(i));
              bookmark = PinterestApi.parseBookmark(text);
              hasMore = bookmark.length() > 0;
              removeCommand(moreCommand);
              removeCommand(likeCommand);
              removeCommand(replyCommand);
              if (hasMore) addCommand(moreCommand);
              if (items.size() > 0) { addCommand(likeCommand); addCommand(replyCommand); }
              refresh();
              navigator.dismissAlert();
              if (items.size() == 0 && (bm == null || bm.length() == 0) && text.indexOf("\"warn\"") != -1) {
                navigator.showAlert(Lang.tr("pinterest.comments_unavailable"), AlertType.INFO);
              }
            }});
          }
          public void onError(final Exception e) {
            navigator.callSerially(new Runnable() { public void run() {
              loading = false; navigator.dismissAlert(); navigator.showAlert(e.toString(), AlertType.ERROR);
            }});
          }
        }));
  }

  private void promptComment(final String prefix) {
    if (!PinterestApi.hasSession()) {
      navigator.showAlert(Lang.tr("pinterest.login_required"), AlertType.WARNING);
      return;
    }
    final TextBox box = new TextBox(Lang.tr("pinterest.comment_action"), prefix == null ? "" : prefix, 500, TextField.ANY);
    final Command send = new Command(Lang.tr("pinterest.send_comment"), Command.OK, 1);
    final Command cancel = new Command(Lang.tr("menu.back"), Command.BACK, 2);
    box.addCommand(send);
    box.addCommand(cancel);
    box.setCommandListener(new javax.microedition.lcdui.CommandListener() {
      public void commandAction(Command c, Displayable d) {
        if (c == cancel) {
          navigator.callSerially(new Runnable() { public void run() { javax.microedition.lcdui.Display.getDisplay(MIDPlay.getInstance()).setCurrent(PinterestCommentsScreen.this); } });
          return;
        }
        if (c == send) {
          final String text = box.getString();
          navigator.callSerially(new Runnable() { public void run() { javax.microedition.lcdui.Display.getDisplay(MIDPlay.getInstance()).setCurrent(PinterestCommentsScreen.this); submitComment(text); } });
        }
      }
    });
    javax.microedition.lcdui.Display.getDisplay(MIDPlay.getInstance()).setCurrent(box);
  }

  private void submitComment(String text) {
    if (loading) return;
    if (text == null || text.trim().length() == 0) {
      navigator.showAlert(Lang.tr("pinterest.comment_empty"), AlertType.WARNING);
      return;
    }
    loading = true;
    navigator.showLoadingAlert(Lang.tr("pinterest.loading"), new Runnable() { public void run() { loading = false; } });
    MIDPlay.startOperation(new HttpTextOperation(
        PinterestApi.commentCreateUrl(pinId, aggregatedId, text.trim()),
        new HttpTextOperation.Listener() {
          public void onText(final String resp) {
            navigator.callSerially(new Runnable() { public void run() {
              loading = false;
              String error = PinterestApi.parseError(resp);
              navigator.dismissAlert();
              if (error.length() > 0) { navigator.showAlert(error, AlertType.ERROR); return; }
              navigator.showAlert(Lang.tr("pinterest.comment_sent"), AlertType.CONFIRMATION);
              load("");
            }});
          }
          public void onError(final Exception e) {
            navigator.callSerially(new Runnable() { public void run() { loading = false; navigator.dismissAlert(); navigator.showAlert(e.toString(), AlertType.ERROR); } });
          }
        }));
  }

  private void replySelected() {
    int index = getSelectedIndex();
    if (index < 0 || index >= items.size()) return;
    String[] c = (String[]) items.elementAt(index);
    String user = c[PinterestApi.COMMENT_USER];
    if (user == null) user = "";
    promptComment(user.length() > 0 ? "@" + user + " " : "");
  }

  private void toggleLikeSelected() {
    if (!PinterestApi.hasSession()) {
      navigator.showAlert(Lang.tr("pinterest.login_required"), AlertType.WARNING);
      return;
    }
    int index = getSelectedIndex();
    if (index < 0 || index >= items.size()) return;
    final String[] c = (String[]) items.elementAt(index);
    final String cid = c[PinterestApi.COMMENT_ID];
    if (cid == null || cid.length() == 0) { navigator.showAlert(Lang.tr("pinterest.error"), AlertType.ERROR); return; }
    final boolean like = !"1".equals(c[PinterestApi.COMMENT_LIKED]);
    if (loading) return;
    loading = true;
    navigator.showLoadingAlert(Lang.tr("pinterest.loading"), new Runnable() { public void run() { loading = false; } });
    MIDPlay.startOperation(new HttpTextOperation(
        PinterestApi.commentLikeUrl(pinId, cid, like),
        new HttpTextOperation.Listener() {
          public void onText(final String resp) {
            navigator.callSerially(new Runnable() { public void run() {
              loading = false;
              String error = PinterestApi.parseError(resp);
              navigator.dismissAlert();
              if (error.length() > 0) { navigator.showAlert(error, AlertType.ERROR); return; }
              c[PinterestApi.COMMENT_LIKED] = like ? "1" : "0";
              try { int lc=Integer.parseInt(c[PinterestApi.COMMENT_LIKES]); lc = like ? lc+1 : Math.max(0,lc-1); c[PinterestApi.COMMENT_LIKES]=Integer.toString(lc);} catch(Exception e){}
              refresh();
              navigator.showAlert(Lang.tr(like ? "pinterest.liked" : "pinterest.unliked"), AlertType.CONFIRMATION);
            }});
          }
          public void onError(final Exception e) {
            navigator.callSerially(new Runnable() { public void run() { loading = false; navigator.dismissAlert(); navigator.showAlert(e.toString(), AlertType.ERROR); } });
          }
        }));
  }
}
