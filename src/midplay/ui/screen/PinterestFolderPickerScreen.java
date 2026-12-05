package midplay.ui.screen;

import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.TextField;
import midplay.MIDPlay;
import midplay.net.HttpTextOperation;
import midplay.net.PinterestApi;
import midplay.store.PinterestFavoritesManager;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.util.Lang;

/**
 * Lets the user choose a destination for saving pins.
 *
 * <p>Local folders keep pins on the device. When a Pinterest account is active (and the caller
 * allows it), the account's real boards are listed too and selected destinations are returned with
 * the {@link #ONLINE_PREFIX}; the caller then saves through the proxy instead of locally. A command
 * creates a brand new local folder or real board on the spot.
 */
public final class PinterestFolderPickerScreen extends List implements CommandListener {
  /** Marks a returned id as a real Pinterest board id instead of a local folder id. */
  public static final String ONLINE_PREFIX = "p:";

  public interface Listener {
    void onFolderSelected(String folderId);
  }

  private final Navigator navigator;
  private final Listener listener;
  private final boolean allowOnline;
  private final Command newFolderCommand =
      new Command(Lang.tr("pinterest.new_folder"), Command.SCREEN, 1);
  private final Command newBoardCommand =
      new Command(Lang.tr("pinterest.new_board"), Command.SCREEN, 2);
  private final Vector folderIds = new Vector();
  private Vector onlineBoards = new Vector();
  private boolean loadingOnline;

  public PinterestFolderPickerScreen(Navigator navigator, String title, Listener listener) {
    this(navigator, title, listener, true);
  }

  public PinterestFolderPickerScreen(
      Navigator navigator, String title, Listener listener, boolean allowOnline) {
    super(title == null ? Lang.tr("pinterest.choose_folder") : title, List.IMPLICIT);
    this.navigator = navigator;
    this.listener = listener;
    this.allowOnline = allowOnline && PinterestApi.hasSession();
    addCommand(newFolderCommand);
    if (this.allowOnline) {
      addCommand(newBoardCommand);
    }
    addCommand(Commands.back());
    setCommandListener(this);
    rebuild();
    if (this.allowOnline) {
      loadOnlineBoards();
    }
  }

  /** Rebuilds the whole list: loose favorites, real boards, then local folders. */
  private void rebuild() {
    int previous = getSelectedIndex();
    deleteAll();
    folderIds.removeAllElements();
    append(Lang.tr("pinterest.loose_favorites"), null);
    folderIds.addElement("");
    for (int i = 0; i < onlineBoards.size(); i++) {
      String[] board = (String[]) onlineBoards.elementAt(i);
      append(
          Lang.tr("pinterest.online_board", PinterestApi.boardLabel(board)),
          null);
      folderIds.addElement(ONLINE_PREFIX + board[PinterestApi.BOARD_ID]);
    }
    Vector folders = PinterestFavoritesManager.getInstance().getFolders();
    for (int i = 0; i < folders.size(); i++) {
      String[] folder = (String[]) folders.elementAt(i);
      append(
          folder[PinterestFavoritesManager.FOLDER_NAME]
              + " ("
              + folder[PinterestFavoritesManager.FOLDER_COUNT]
              + ")",
          null);
      folderIds.addElement(folder[PinterestFavoritesManager.FOLDER_ID]);
    }
    if (previous >= 0 && previous < size()) {
      setSelectedIndex(previous, true);
    }
  }

  private void loadOnlineBoards() {
    if (loadingOnline) {
      return;
    }
    loadingOnline = true;
    MIDPlay.startOperation(
        new HttpTextOperation(
            PinterestApi.myBoardsUrl(""),
            new HttpTextOperation.Listener() {
              public void onText(final String text) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loadingOnline = false;
                        if (PinterestApi.parseError(text).length() > 0) {
                          return;
                        }
                        onlineBoards = PinterestApi.parseBoards(text);
                        rebuild();
                      }
                    });
              }

              public void onError(Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loadingOnline = false;
                      }
                    });
              }
            }));
  }

  public void commandAction(Command c, Displayable d) {
    if (c == Commands.back()) {
      navigator.back();
    } else if (c == newFolderCommand) {
      promptNewFolder();
    } else if (c == newBoardCommand) {
      promptNewBoard();
    } else if (c == List.SELECT_COMMAND) {
      int index = getSelectedIndex();
      if (index < 0 || index >= folderIds.size()) {
        return;
      }
      String id = (String) folderIds.elementAt(index);
      navigator.back();
      if (listener != null) {
        listener.onFolderSelected(id);
      }
    }
  }

  private void promptNewFolder() {
    promptName(
        Lang.tr("pinterest.new_folder"),
        Lang.tr("pinterest.folder_name"),
        new NameHandler() {
          public void onName(final String name) {
            final String id = PinterestFavoritesManager.getInstance().createFolder(name);
            if (id == null) {
              navigator.showAlert(
                  Lang.tr("pinterest.folder_name_required"), AlertType.ERROR);
              return;
            }
            selectAfterCreate(id);
          }
        });
  }

  private void promptNewBoard() {
    promptName(
        Lang.tr("pinterest.new_board"),
        Lang.tr("pinterest.board_name"),
        new NameHandler() {
          public void onName(String name) {
            createOnlineBoard(name);
          }
        });
  }

  private interface NameHandler {
    void onName(String name);
  }

  private void promptName(String title, String label, final NameHandler handler) {
    final Form form = new Form(title);
    final TextField name = new TextField(label, "", 60, TextField.ANY);
    form.append(name);
    form.addCommand(Commands.ok());
    form.addCommand(Commands.cancel());
    form.setCommandListener(
        new CommandListener() {
          public void commandAction(Command c, Displayable d) {
            if (c == Commands.cancel()) {
              navigator.closeDialog();
              return;
            }
            if (c != Commands.ok()) {
              return;
            }
            final String value = name.getString().trim();
            if (value.length() == 0) {
              navigator.showAlert(Lang.tr("pinterest.folder_name_required"), AlertType.ERROR);
              return;
            }
            navigator.restoreDialogAndThen(
                new Runnable() {
                  public void run() {
                    handler.onName(value);
                  }
                });
          }
        });
    navigator.showDialog(form);
  }

  private void createOnlineBoard(final String name) {
    navigator.showLoadingAlert(Lang.tr("pinterest.saving_online"));
    MIDPlay.startOperation(
        new HttpTextOperation(
            PinterestApi.boardCreateUrl(name, "", "public"),
            new HttpTextOperation.Listener() {
              public void onText(final String text) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        navigator.dismissAlert();
                        final String[] board = PinterestApi.parseBoard(text);
                        if (board == null) {
                          navigator.showAlert(
                              onlineError(text, Lang.tr("pinterest.online_save_error")),
                              AlertType.ERROR);
                          return;
                        }
                        onlineBoards.insertElementAt(board, 0);
                        rebuild();
                        selectAfterCreate(ONLINE_PREFIX + board[PinterestApi.BOARD_ID]);
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        navigator.dismissAlert();
                        navigator.showAlert(
                            Lang.tr("pinterest.online_save_error"), AlertType.ERROR);
                      }
                    });
              }
            }));
  }

  private void selectAfterCreate(final String id) {
    navigator.back();
    if (listener != null) {
      listener.onFolderSelected(id);
    }
  }

  static String onlineError(String json, String fallback) {
    String error = PinterestApi.parseError(json);
    return error.length() == 0 ? fallback : error;
  }
}
