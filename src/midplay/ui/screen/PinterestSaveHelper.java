package midplay.ui.screen;

import java.util.Vector;
import midplay.store.PinterestFavoritesManager;
import midplay.ui.Navigator;

/** Saves pins into local folders only (online Pinterest board save was removed). */
public final class PinterestSaveHelper {
  public interface Listener {
    /**
     * @param saved how many pins were stored
     * @param total how many were offered
     */
    void onFinished(int saved, int total);
  }

  private PinterestSaveHelper() {}

  public static void save(
      final Navigator navigator,
      final Vector pins,
      final String targetId,
      final Listener listener) {
    if (pins == null || pins.size() == 0) {
      listener.onFinished(0, 0);
      return;
    }
    int added = PinterestFavoritesManager.getInstance().savePins(pins, targetId);
    listener.onFinished(added, pins.size());
  }
}
