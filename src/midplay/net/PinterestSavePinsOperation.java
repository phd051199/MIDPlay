package midplay.net;

import java.util.Vector;
import midplay.util.Utils;

/**
 * Saves (repins) several pins into one real Pinterest board through the proxy.
 *
 * <p>The proxy performs one Pinterest "repin" per request, so this operation walks the list
 * sequentially and counts the successes. Failures on individual pins (already saved, removed pin,
 * etc.) do not stop the batch; only a lost session aborts early.
 */
public final class PinterestSavePinsOperation extends NetworkOperation {
  public interface Listener {
    void onSaved(int saved, int total, boolean loginRequired);

    void onError(Exception e);
  }

  private final String boardId;
  private final Vector pinIds = new Vector();
  private final Listener listener;

  public PinterestSavePinsOperation(String boardId, Vector pins, Listener listener) {
    this.boardId = boardId == null ? "" : boardId;
    this.listener = listener;
    if (pins != null) {
      for (int i = 0; i < pins.size(); i++) {
        String[] pin = (String[]) pins.elementAt(i);
        String id = pin[PinterestApi.PIN_ID];
        if (id != null && id.length() > 0) {
          pinIds.addElement(id);
        }
      }
    }
  }

  protected void execute() {
    if (boardId.length() == 0 || pinIds.size() == 0) {
      listener.onSaved(0, pinIds.size(), false);
      return;
    }
    int saved = 0;
    boolean loginRequired = false;
    for (int i = 0; i < pinIds.size(); i++) {
      if (isStopped()) {
        return;
      }
      String pinId = (String) pinIds.elementAt(i);
      try {
        Network connection = new Network();
        network = connection;
        String text =
            Utils.bytesToUtf8(
                connection.sendHttpGetBytes(PinterestApi.boardSaveUrl(boardId, pinId)));
        String error = PinterestApi.parseError(text);
        if (error.length() == 0) {
          saved++;
        } else if (error.indexOf("conta") >= 0 || error.indexOf("login") >= 0) {
          loginRequired = true;
          break;
        }
      } catch (Exception e) {
        // Keep going: one bad pin should not lose the rest of the selection.
      }
    }
    if (!isStopped()) {
      listener.onSaved(saved, pinIds.size(), loginRequired);
    }
  }

  protected void handleError(Exception e) {
    if (!isStopped()) {
      listener.onError(e);
    }
  }
}
