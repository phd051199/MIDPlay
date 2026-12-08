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
import midplay.net.HttpTextOperation;
import midplay.net.PinterestApi;
import midplay.net.PinterestImageDownloadOperation;
import midplay.store.PinterestFavoritesManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.ui.PlayerNavHelper;
import midplay.ui.Sharing;
import midplay.util.Lang;
import midplay.util.Utils;

/** Details of one Pinterest pin, with its image and links to the author and board. */
public final class PinterestPinScreen extends BaseForm {
  private final String[] pin;
  private final ImageItem imageItem = new ImageItem(null, null, ImageItem.LAYOUT_CENTER, null);
  private final StringItem content = new StringItem(null, "");
  private final Command imageCommand;
  private final Command relatedCommand;
  private final Command authorCommand;
  private final Command boardCommand;
  private final Command saveCommand;
  private final Command removeSavedCommand;
  private final Command shareCommand;
  private final Command downloadCommand;
  private final Command commentsCommand;
  private final Command likeCommand;
  private final Command unlikeCommand;
  private boolean loading;

  public PinterestPinScreen(Navigator navigator, String[] pin) {
    super(Lang.tr("pinterest.pin"), navigator);
    this.pin = pin == null ? new String[PinterestApi.PIN_SIZE] : pin;
    for (int i = 0; i < this.pin.length; i++) {
      if (this.pin[i] == null) {
        this.pin[i] = "";
      }
    }
    append(imageItem);
    content.setText(PinterestApi.pinDetails(this.pin));
    append(content);
    imageCommand = new Command(Lang.tr("pinterest.view_image"), Command.SCREEN, 1);
    relatedCommand = new Command(Lang.tr("pinterest.related"), Command.SCREEN, 2);
    authorCommand = new Command(Lang.tr("pinterest.author"), Command.SCREEN, 3);
    boardCommand = new Command(Lang.tr("pinterest.board"), Command.SCREEN, 3);
    saveCommand = new Command(Lang.tr("pinterest.save"), Command.SCREEN, 4);
    removeSavedCommand = new Command(Lang.tr("pinterest.remove_saved"), Command.SCREEN, 4);
    shareCommand = new Command(Lang.tr("pinterest.share"), Command.SCREEN, 5);
    downloadCommand = new Command(Lang.tr("pinterest.download"), Command.SCREEN, 6);
    commentsCommand = new Command(Lang.tr("pinterest.comments_action"), Command.SCREEN, 2);
    likeCommand = new Command(Lang.tr("pinterest.like"), Command.SCREEN, 4);
    unlikeCommand = new Command(Lang.tr("pinterest.unlike"), Command.SCREEN, 4);
    if (imageUrl().length() > 0) {
      addCommand(imageCommand);
    }
    if (this.pin[PinterestApi.PIN_USER].length() > 0) {
      addCommand(authorCommand);
    }
    if (this.pin[PinterestApi.PIN_BOARD_USER].length() > 0
        && this.pin[PinterestApi.PIN_BOARD_SLUG].length() > 0) {
      addCommand(boardCommand);
    }
    if (this.pin[PinterestApi.PIN_ID].length() > 0) {
      addCommand(shareCommand);
      addCommand(commentsCommand);
      updateSaveCommands();
      updateLikeCommands();
    }
    if (this.pin[PinterestApi.PIN_ID].length() > 0
        || this.pin[PinterestApi.PIN_TITLE].length() > 0
        || this.pin[PinterestApi.PIN_DESCRIPTION].length() > 0) {
      addCommand(relatedCommand);
    }
    if (imageUrl().length() > 0) {
      addCommand(downloadCommand);
    }
    addCommand(Commands.playerNowPlaying());
    loadImage();
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == Commands.playerNowPlaying()) {
      PlayerNavHelper.showNowPlaying(navigator);
    } else if (c == imageCommand) {
      navigator.forward(new PinterestImageViewer(navigator, Lang.tr("pinterest.pin"), imageUrl()));
    } else if (c == relatedCommand) {
      loadRelated();
    } else if (c == authorCommand) {
      navigator.forward(new PinterestUserScreen(navigator, pin[PinterestApi.PIN_USER]));
    } else if (c == boardCommand) {
      String[] board = new String[PinterestApi.BOARD_SIZE];
      board[PinterestApi.BOARD_NAME] = pin[PinterestApi.PIN_BOARD_NAME];
      board[PinterestApi.BOARD_USER] = pin[PinterestApi.PIN_BOARD_USER];
      board[PinterestApi.BOARD_SLUG] = pin[PinterestApi.PIN_BOARD_SLUG];
      navigator.forward(new PinterestBoardScreen(navigator, board));
    } else if (c == saveCommand) {
      save();
    } else if (c == removeSavedCommand) {
      PinterestFavoritesManager.getInstance().removePin(pin[PinterestApi.PIN_ID]);
      updateSaveCommands();
      navigator.showAlert(Lang.tr("pinterest.removed_saved"), AlertType.CONFIRMATION);
    } else if (c == shareCommand) {
      share();
    } else if (c == downloadCommand) {
      downloadPin();
    } else if (c == commentsCommand) {
      openComments();
    } else if (c == likeCommand) {
      toggleLike(true);
    } else if (c == unlikeCommand) {
      toggleLike(false);
    }
  }

  private void updateLikeCommands() {
    removeCommand(likeCommand);
    removeCommand(unlikeCommand);
    if (!PinterestApi.hasSession() || pin[PinterestApi.PIN_ID].length() == 0) return;
    // Pinterest no longer exposes a reliable liked state in anonymous/detail payloads.
    // Show both actions when state is unknown.
    String liked = pin[PinterestApi.PIN_LIKED];
    if ("1".equals(liked)) {
      addCommand(unlikeCommand);
    } else if ("0".equals(liked)) {
      addCommand(likeCommand);
    } else {
      addCommand(likeCommand);
      addCommand(unlikeCommand);
    }
  }

  private void openComments() {
    if (loading) return;
    navigator.forward(new PinterestCommentsScreen(navigator, pin[PinterestApi.PIN_ID], pin[PinterestApi.PIN_AGGREGATED_ID], PinterestApi.pinLabel(pin)));
  }

  private void toggleLike(final boolean like) {
    if (loading) return;
    if (!PinterestApi.hasSession()) {
      navigator.showAlert(Lang.tr("pinterest.login_required"), AlertType.WARNING);
      return;
    }
    loading = true;
    navigator.showLoadingAlert(Lang.tr("pinterest.loading"), new Runnable(){ public void run(){ loading=false; }});
    MIDPlay.startOperation(new HttpTextOperation(PinterestApi.pinLikeUrl(pin[PinterestApi.PIN_ID], like), new HttpTextOperation.Listener(){
      public void onText(final String text) {
        navigator.callSerially(new Runnable(){ public void run(){
          loading = false;
          String error = PinterestApi.parseError(text);
          navigator.dismissAlert();
          if (error.length() > 0) { navigator.showAlert(error, AlertType.ERROR); return; }
          pin[PinterestApi.PIN_LIKED] = like ? "1" : "0";
          try {
            int rc = Integer.parseInt(pin[PinterestApi.PIN_REACTION_COUNT]);
            rc = like ? rc + 1 : Math.max(0, rc - 1);
            pin[PinterestApi.PIN_REACTION_COUNT] = Integer.toString(rc);
          } catch (Exception e) {}
          content.setText(PinterestApi.pinDetails(pin));
          updateLikeCommands();
          navigator.showAlert(Lang.tr(like ? "pinterest.liked" : "pinterest.unliked"), AlertType.CONFIRMATION);
        }});
      }
      public void onError(final Exception e) {
        navigator.callSerially(new Runnable(){ public void run(){ loading=false; navigator.dismissAlert(); navigator.showAlert(e.toString(), AlertType.ERROR); }});
      }
    }));
  }

  private void loadRelated() {
    if (loading) {
      return;
    }
    final String id = pin[PinterestApi.PIN_ID];
    final String title = pin[PinterestApi.PIN_TITLE];
    final String description = pin[PinterestApi.PIN_DESCRIPTION];
    loading = true;
    navigator.showLoadingAlert(
        Lang.tr("pinterest.loading"),
        new Runnable() {
          public void run() {
            loading = false;
          }
        });
    MIDPlay.startOperation(
        new HttpTextOperation(
            PinterestApi.relatedUrl(id, title, description, ""),
            new HttpTextOperation.Listener() {
              public void onText(final String text) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loading = false;
                        String error = PinterestApi.parseError(text);
                        if (error.length() > 0) {
                          navigator.dismissAlert();
                          navigator.showAlert(error, AlertType.ERROR);
                          return;
                        }
                        Vector pins = PinterestApi.parsePins(text);
                        if (pins.size() == 0) {
                          navigator.dismissAlert();
                          navigator.showAlert(Lang.tr("pinterest.empty"), AlertType.INFO);
                          return;
                        }
                        String query =
                            description.length() == 0 ? title : title + " " + description;
                        navigator.forward(
                            new PinterestResultsScreen(
                                navigator,
                                PinterestResultsScreen.SOURCE_RELATED_PINS,
                                id,
                                query,
                                "",
                                "",
                                Lang.tr("pinterest.related"),
                                pins,
                                PinterestApi.parseBookmark(text)));
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loading = false;
                        navigator.dismissAlert();
                        navigator.showAlert(e.toString(), AlertType.ERROR);
                      }
                    });
              }
            }));
  }

  private void updateSaveCommands() {
    if (PinterestFavoritesManager.getInstance().isPinSaved(pin[PinterestApi.PIN_ID])) {
      removeCommand(saveCommand);
      addCommand(removeSavedCommand);
    } else {
      removeCommand(removeSavedCommand);
      addCommand(saveCommand);
    }
  }

  private void save() {
    navigator.forward(
        new PinterestFolderPickerScreen(
            navigator,
            Lang.tr("pinterest.save_to_folder"),
            new PinterestFolderPickerScreen.Listener() {
              public void onFolderSelected(final String folderId) {
                Vector pins = new Vector();
                pins.addElement(pin);
                PinterestSaveHelper.save(
                    navigator,
                    pins,
                    folderId,
                    new PinterestSaveHelper.Listener() {
                      public void onFinished(int saved, int total) {
                        updateSaveCommands();
                        if (saved > 0) {
                          navigator.showAlert(Lang.tr("pinterest.saved_pin"), AlertType.CONFIRMATION);
                        } else {
                          String folder = PinterestFavoritesManager.getInstance().getFolderName(folderId);
                          navigator.showAlert(Lang.tr("pinterest.already_in_folder", folder), AlertType.INFO);
                        }
                      }
                    });
              }
            }));
  }

  private void share() {
    Sharing.toMPGram(this, PinterestApi.pinLabel(pin) + "\n" + PinterestApi.pinShareUrl(pin));
  }

  private void downloadPin() {
    if (loading) {
      return;
    }
    final String source = imageUrl();
    if (source.length() == 0) {
      navigator.showAlert(Lang.tr("pinterest.download_error"), AlertType.ERROR);
      return;
    }
    loading = true;
    navigator.showLoadingAlert(
        Lang.tr("pinterest.downloading"),
        new Runnable() {
          public void run() {
            loading = false;
          }
        });
    MIDPlay.startOperation(
        new PinterestImageDownloadOperation(
            source,
            "pin_" + pin[PinterestApi.PIN_ID] + ".jpg",
            new PinterestImageDownloadOperation.Listener() {
              public void onDownloaded(final String path) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        loading = false;
                        navigator.dismissAlert();
                        navigator.showAlert(
                            Lang.tr("pinterest.downloaded", path), AlertType.CONFIRMATION);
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
                            Lang.tr("pinterest.download_error"), AlertType.ERROR);
                      }
                    });
              }
            }));
  }

  private String imageUrl() {
    String large = pin[PinterestApi.PIN_IMAGE_LARGE];
    if (large == null || large.length() == 0) {
      large = pin[PinterestApi.PIN_IMAGE];
    }
    return large == null ? "" : large;
  }

  private void loadImage() {
    String url = imageUrl();
    if (url.length() == 0) {
      return;
    }
    MIDPlay.startOperation(
        new BinaryImageLoadOperation(
            PinterestApi.imageUrl(url),
            new BinaryImageLoadOperation.Listener() {
              public void onImageLoaded(final Image image) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        imageItem.setImage(Utils.resizeImageToFitInside(image, 180, 220));
                      }
                    });
              }

              public void onImageLoadError(Exception e) {
                // The text details are still useful when the image server is unavailable.
              }
            }));
  }
}
