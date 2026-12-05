package midplay.ui.screen;

import java.util.Vector;
import midplay.MIDPlay;
import midplay.net.PinterestSavePinsOperation;
import midplay.store.PinterestFavoritesManager;
import midplay.ui.Navigator;
import midplay.util.Lang;

/**
 * Routes a "save pins" action to the right place: a local folder when the target is local, or the
 * real Pinterest account through the proxy when the target came from the online board list.
 */
public final class PinterestSaveHelper {
  public interface Listener {
    /**
     * @param saved how many pins were stored
     * @param total how many were offered
     * @param online true when the target was a real Pinterest board
     * @param loginRequired true when Pinterest rejected the session mid-save
     */
    void onFinished(int saved, int total, boolean online, boolean loginRequired);
  }

  private PinterestSaveHelper() {}

  public static boolean isOnline(String targetId) {
    return targetId != null && targetId.startsWith(PinterestFolderPickerScreen.ONLINE_PREFIX);
  }

  public static String onlineBoardId(String targetId) {
    if (!isOnline(targetId)) {
      return "";
    }
    return targetId.substring(PinterestFolderPickerScreen.ONLINE_PREFIX.length());
  }

  public static void save(
      final Navigator navigator,
      final Vector pins,
      final String targetId,
      final Listener listener) {
    if (pins == null || pins.size() == 0) {
      listener.onFinished(0, 0, isOnline(targetId), false);
      return;
    }
    if (!isOnline(targetId)) {
      int added = PinterestFavoritesManager.getInstance().savePins(pins, targetId);
      listener.onFinished(added, pins.size(), false, false);
      return;
    }

    navigator.showLoadingAlert(Lang.tr("pinterest.saving_online"));
    MIDPlay.startOperation(
        new PinterestSavePinsOperation(
            onlineBoardId(targetId),
            pins,
            new PinterestSavePinsOperation.Listener() {
              public void onSaved(
                  final int saved, final int total, final boolean loginRequired) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        navigator.dismissAlert();
                        listener.onFinished(saved, total, true, loginRequired);
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        navigator.dismissAlert();
                        listener.onFinished(0, pins.size(), true, false);
                      }
                    });
              }
            }));
  }
}
