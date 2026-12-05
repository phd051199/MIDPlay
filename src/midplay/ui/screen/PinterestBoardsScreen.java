package midplay.ui.screen;

import java.util.Vector;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.TextField;
import midplay.MIDPlay;
import midplay.net.HttpTextOperation;
import midplay.net.PinterestApi;
import midplay.ui.BaseList;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.util.Lang;

/**
 * The logged-in account's real Pinterest boards. Unlike the local favorites, everything here is
 * created, renamed and deleted on Pinterest itself through the proxy, so the changes show up on the
 * website and on other devices.
 */
public final class PinterestBoardsScreen extends BaseList {
  private final Command newBoardCommand;
  private final Command openCommand;
  private final Command renameCommand;
  private final Command deleteCommand;
  private final Command moreCommand;
  private Vector boards = new Vector();
  private String bookmark = "";
  private boolean hasMore;
  private boolean loaded;
  private boolean loading;

  public PinterestBoardsScreen(Navigator navigator) {
    super(Lang.tr("pinterest.my_boards"), navigator);
    newBoardCommand = new Command(Lang.tr("pinterest.new_board"), Command.SCREEN, 1);
    openCommand = new Command(Lang.tr("pinterest.open"), Command.SCREEN, 2);
    renameCommand = new Command(Lang.tr("pinterest.rename_board"), Command.SCREEN, 3);
    deleteCommand = new Command(Lang.tr("pinterest.delete_board"), Command.SCREEN, 4);
    moreCommand = new Command(Lang.tr("pinterest.more"), Command.SCREEN, 5);
    addCommand(newBoardCommand);
    addCommand(openCommand);
    addCommand(renameCommand);
    addCommand(deleteCommand);
    updateCommands();
  }

  protected void showNotify() {
    super.showNotify();
    if (!loaded) {
      loaded = true;
      reload(null);
    }
  }

  protected void populateItems() {
    if (boards.size() == 0) {
      append(Lang.tr("pinterest.my_boards_empty"), null);
      return;
    }
    for (int i = 0; i < boards.size(); i++) {
      append(PinterestApi.boardLabel((String[]) boards.elementAt(i)), null);
    }
  }

  private void loadCovers() {
    String[] urls = new String[boards.size()];
    for (int i = 0; i < boards.size(); i++) {
      urls[i] = ((String[]) boards.elementAt(i))[PinterestApi.BOARD_COVER];
    }
    loadArt(urls);
  }

  private void updateCommands() {
    boolean hasItems = boards.size() > 0;
    setCommandVisible(openCommand, hasItems);
    setCommandVisible(renameCommand, hasItems);
    setCommandVisible(deleteCommand, hasItems);
    setCommandVisible(moreCommand, hasMore);
  }

  private void setCommandVisible(Command command, boolean visible) {
    if (visible) {
      addCommand(command);
    } else {
      removeCommand(command);
    }
  }

  protected void handleSelection() {
    openSelected();
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == newBoardCommand) {
      createBoard();
    } else if (c == openCommand) {
      openSelected();
    } else if (c == renameCommand) {
      renameBoard();
    } else if (c == deleteCommand) {
      deleteBoard();
    } else if (c == moreCommand) {
      loadMore();
    }
  }

  private String[] selectedBoard() {
    int index = getSelectedIndex();
    if (index < 0 || index >= boards.size()) {
      return null;
    }
    return (String[]) boards.elementAt(index);
  }

  private void openSelected() {
    String[] board = selectedBoard();
    if (board != null) {
      navigator.forward(new PinterestBoardScreen(navigator, board));
    }
  }

  private void createBoard() {
    final Form form = new Form(Lang.tr("pinterest.new_board"));
    final TextField name =
        new TextField(Lang.tr("pinterest.board_name"), "", 60, TextField.ANY);
    final TextField description =
        new TextField(Lang.tr("pinterest.board_description"), "", 200, TextField.ANY);
    final javax.microedition.lcdui.ChoiceGroup privacy =
        new javax.microedition.lcdui.ChoiceGroup(Lang.tr("pinterest.board_privacy"), javax.microedition.lcdui.Choice.EXCLUSIVE);
    privacy.append(Lang.tr("pinterest.board_public"), null);
    privacy.append(Lang.tr("pinterest.board_secret"), null);
    privacy.setSelectedIndex(0, true);
    form.append(name);
    form.append(description);
    form.append(privacy);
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
              navigator.showAlert(
                  Lang.tr("pinterest.board_name_required"), AlertType.ERROR);
              return;
            }
            final String desc = description.getString().trim();
            final String priv = privacy.getSelectedIndex() == 1 ? "secret" : "public";
            navigator.restoreDialogAndThen(
                new Runnable() {
                  public void run() {
                    mutate(
                        PinterestApi.boardCreateUrl(value, desc, priv),
                        Lang.tr("pinterest.board_created"));
                  }
                });
          }
        });
    navigator.showDialog(form);
  }

  private void renameBoard() {
    final String[] board = selectedBoard();
    if (board == null) {
      return;
    }
    final Form form = new Form(Lang.tr("pinterest.edit_board"));
    final TextField name =
        new TextField(Lang.tr("pinterest.board_name"), board[PinterestApi.BOARD_NAME], 60, TextField.ANY);
    final TextField description =
        new TextField(Lang.tr("pinterest.board_description"), "", 200, TextField.ANY);
    final javax.microedition.lcdui.ChoiceGroup privacy =
        new javax.microedition.lcdui.ChoiceGroup(Lang.tr("pinterest.board_privacy"), javax.microedition.lcdui.Choice.EXCLUSIVE);
    privacy.append(Lang.tr("pinterest.board_public"), null);
    privacy.append(Lang.tr("pinterest.board_secret"), null);
    privacy.setSelectedIndex(0, true);
    form.append(name);
    form.append(description);
    form.append(privacy);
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
              navigator.showAlert(
                  Lang.tr("pinterest.board_name_required"), AlertType.ERROR);
              return;
            }
            final String desc = description.getString().trim();
            final String priv = privacy.getSelectedIndex() == 1 ? "secret" : "public";
            navigator.restoreDialogAndThen(
                new Runnable() {
                  public void run() {
                    mutate(
                        PinterestApi.boardEditUrl(board[PinterestApi.BOARD_ID], value, desc, priv),
                        Lang.tr("pinterest.board_renamed"));
                  }
                });
          }
        });
    navigator.showDialog(form);
  }

  private void deleteBoard() {
    final String[] board = selectedBoard();
    if (board == null) {
      return;
    }
    navigator.showConfirmationAlert(
        Lang.tr("pinterest.delete_board_confirm", board[PinterestApi.BOARD_NAME]),
        new Runnable() {
          public void run() {
            mutate(
                PinterestApi.boardDeleteUrl(board[PinterestApi.BOARD_ID]),
                Lang.tr("pinterest.board_deleted"));
          }
        },
        AlertType.WARNING);
  }

  /** Runs one mutating request, then reloads the list and reports the result. */
  private void mutate(String url, final String successMessage) {
    if (loading) {
      return;
    }
    loading = true;
    navigator.showLoadingAlert(Lang.tr("pinterest.saving_online"));
    MIDPlay.startOperation(
        new HttpTextOperation(
            url,
            new HttpTextOperation.Listener() {
              public void onText(final String text) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        navigator.dismissAlert();
                        loading = false;
                        String error = PinterestApi.parseError(text);
                        if (error.length() > 0) {
                          navigator.showAlert(error, AlertType.ERROR, PinterestBoardsScreen.this);
                          return;
                        }
                        reload(successMessage);
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        navigator.dismissAlert();
                        loading = false;
                        navigator.showAlert(
                            Lang.tr("pinterest.online_save_error"),
                            AlertType.ERROR,
                            PinterestBoardsScreen.this);
                      }
                    });
              }
            }));
  }

  private void reload(final String successMessage) {
    if (loading) {
      return;
    }
    loading = true;
    navigator.showLoadingAlert(Lang.tr("pinterest.loading"));
    MIDPlay.startOperation(
        new HttpTextOperation(
            PinterestApi.myBoardsUrl(""),
            new HttpTextOperation.Listener() {
              public void onText(final String text) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loading = false;
                        navigator.dismissAlert();
                        String error = PinterestApi.parseError(text);
                        if (error.length() > 0) {
                          navigator.showAlert(error, AlertType.ERROR, PinterestBoardsScreen.this);
                          return;
                        }
                        boards = PinterestApi.parseBoards(text);
                        bookmark = PinterestApi.parseBookmark(text);
                        hasMore = bookmark.length() > 0 && boards.size() > 0;
                        refresh();
                        updateCommands();
                        loadCovers();
                        if (successMessage != null) {
                          navigator.showAlert(
                              successMessage, AlertType.CONFIRMATION, PinterestBoardsScreen.this);
                        }
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loading = false;
                        navigator.dismissAlert();
                        navigator.showAlert(
                            Lang.tr("pinterest.error"), AlertType.ERROR, PinterestBoardsScreen.this);
                      }
                    });
              }
            }));
  }

  private void loadMore() {
    if (loading || !hasMore) {
      return;
    }
    loading = true;
    navigator.showLoadingAlert(Lang.tr("pinterest.loading"));
    MIDPlay.startOperation(
        new HttpTextOperation(
            PinterestApi.myBoardsUrl(bookmark),
            new HttpTextOperation.Listener() {
              public void onText(final String text) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loading = false;
                        navigator.dismissAlert();
                        String error = PinterestApi.parseError(text);
                        if (error.length() > 0) {
                          navigator.showAlert(error, AlertType.ERROR, PinterestBoardsScreen.this);
                          return;
                        }
                        Vector more = PinterestApi.parseBoards(text);
                        String newBookmark = PinterestApi.parseBookmark(text);
                        boolean end = newBookmark.length() == 0 || newBookmark.equals(bookmark);
                        int added = 0;
                        for (int i = 0; i < more.size(); i++) {
                          String[] b = (String[]) more.elementAt(i);
                          if (!containsBoard(b[PinterestApi.BOARD_ID])) {
                            boards.addElement(b);
                            added++;
                          }
                        }
                        bookmark = newBookmark;
                        hasMore = !end && added > 0;
                        refresh();
                        updateCommands();
                        loadCovers();
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loading = false;
                        navigator.dismissAlert();
                        navigator.showAlert(
                            Lang.tr("pinterest.error"), AlertType.ERROR, PinterestBoardsScreen.this);
                      }
                    });
              }
            }));
  }

  private boolean containsBoard(String id) {
    if (id == null) return false;
    for (int i = 0; i < boards.size(); i++) {
      String[] b = (String[]) boards.elementAt(i);
      if (id.equals(b[PinterestApi.BOARD_ID])) return true;
    }
    return false;
  }
}
