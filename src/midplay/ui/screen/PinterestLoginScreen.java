package midplay.ui.screen;

import java.util.Timer;
import java.util.TimerTask;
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
import midplay.store.PinterestAccountsManager;
import midplay.ui.BaseForm;
import midplay.ui.Navigator;
import midplay.util.Lang;
import midplay.util.Utils;

/**
 * Pinterest sign-in. The proxy generates a QR code and the user confirms it in the Pinterest app
 * on another device; this screen only shows the small PNG and polls the proxy. No Pinterest page
 * is loaded on the phone, so old MIDP devices never handle HTTPS or a large HTML document.
 */
public final class PinterestLoginScreen extends BaseForm {
  private static final long POLL_INTERVAL_MS = 3000L;
  private static final long EXPIRE_MS = 5L * 60L * 1000L;

  private final StringItem status = new StringItem(null, "");
  private final ImageItem qrImage = new ImageItem(null, null, ImageItem.LAYOUT_CENTER, null);
  private final Command refreshCommand;

  private String sessionToken = "";
  private Timer timer;
  private long startedAt;
  private boolean polling;
  private boolean starting;
  private boolean finished;
  private boolean closed;

  public PinterestLoginScreen(Navigator navigator) {
    super(Lang.tr("pinterest.login_title"), navigator);
    append(status);
    append(qrImage);
    status.setText(Lang.tr("pinterest.login_starting"));
    refreshCommand = new Command(Lang.tr("pinterest.login_refresh"), Command.SCREEN, 1);
    addCommand(refreshCommand);
    // Some MIDP runtimes do not call showNotify() for Form screens, which left the screen stuck
    // on "requesting QR code" until the user pressed the refresh command. Start the request here
    // too; startLogin() is guarded so showNotify() cannot start a second one.
    startLogin();
  }

  protected void showNotify() {
    super.showNotify();
    if (finished) {
      return;
    }
    if (sessionToken.length() == 0) {
      if (!starting) {
        startLogin();
      }
    } else if (!polling) {
      startPolling();
    }
  }

  protected void hideNotify() {
    stopPolling();
  }

  protected boolean onBackPressed() {
    closed = true;
    stopPolling();
    return false;
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == refreshCommand) {
      startLogin();
    }
  }

  private void startLogin() {
    if (starting) {
      return;
    }
    starting = true;
    finished = false;
    closed = false;
    sessionToken = "";
    stopPolling();
    qrImage.setImage(null);
    status.setText(Lang.tr("pinterest.login_starting"));
    MIDPlay.startOperation(
        new HttpTextOperation(
            PinterestApi.qrStartUrl(),
            new HttpTextOperation.Listener() {
              public void onText(final String text) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        starting = false;
                        if (closed) {
                          return;
                        }
                        String error = PinterestApi.parseError(text);
                        String token = PinterestApi.parseSessionToken(text);
                        if (error.length() > 0 || token.length() == 0) {
                          status.setText(
                              error.length() > 0 ? error : Lang.tr("pinterest.login_error"));
                          return;
                        }
                        sessionToken = token;
                        status.setText(Lang.tr("pinterest.image_loading"));
                        loadQrImage();
                      }
                    });
              }

              public void onError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        starting = false;
                        if (!closed) {
                          status.setText(Lang.tr("pinterest.login_error"));
                        }
                      }
                    });
              }
            }));
  }

  private void loadQrImage() {
    final String token = sessionToken;
    MIDPlay.startOperation(
        new BinaryImageLoadOperation(
            PinterestApi.qrImageUrl(token),
            new BinaryImageLoadOperation.Listener() {
              public void onImageLoaded(final Image image) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        if (closed || !token.equals(sessionToken)) {
                          return;
                        }
                        qrImage.setImage(Utils.resizeImageToFitInside(image, 168, 168));
                        status.setText(Lang.tr("pinterest.login_scan"));
                        startPolling();
                      }
                    });
              }

              public void onImageLoadError(final Exception e) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        if (!closed) {
                          status.setText(Lang.tr("pinterest.image_error"));
                        }
                      }
                    });
              }
            }));
  }

  private void startPolling() {
    stopPolling();
    startedAt = System.currentTimeMillis();
    timer = new Timer();
    timer.schedule(
        new TimerTask() {
          public void run() {
            poll();
          }
        },
        1200L,
        POLL_INTERVAL_MS);
  }

  private void stopPolling() {
    if (timer != null) {
      timer.cancel();
      timer = null;
    }
    polling = false;
  }

  private void poll() {
    if (closed || finished || polling || sessionToken.length() == 0) {
      return;
    }
    if (System.currentTimeMillis() - startedAt > EXPIRE_MS) {
      stopPolling();
      navigator.callSerially(
          new Runnable() {
            public void run() {
              if (!closed) {
                status.setText(Lang.tr("pinterest.login_expired"));
              }
            }
          });
      return;
    }
    polling = true;
    final String token = sessionToken;
    MIDPlay.startOperation(
        new HttpTextOperation(
            PinterestApi.qrPollUrl(token),
            new HttpTextOperation.Listener() {
              public void onText(final String text) {
                navigator.callSerially(
                    new Runnable() {
                      public void run() {
                        polling = false;
                        if (closed || finished || !token.equals(sessionToken)) {
                          return;
                        }
                        String next = PinterestApi.parseSessionToken(text);
                        if (next.length() > 0) {
                          finishLogin(next, text);
                          return;
                        }
                        String error = PinterestApi.parseError(text);
                        if (error.length() > 0) {
                          status.setText(error);
                          return;
                        }
                        String state = PinterestApi.parseQrStatus(text);
                        status.setText(
                            "scanned".equals(state)
                                ? Lang.tr("pinterest.login_scanned")
                                : Lang.tr("pinterest.login_waiting"));
                      }
                    });
              }

              public void onError(final Exception e) {
                polling = false;
              }
            }));
  }

  private void finishLogin(String token, String response) {
    finished = true;
    closed = true;
    stopPolling();
    String user = PinterestApi.parseAccount(response);
    if (user.length() == 0) {
      user = Lang.tr("pinterest.account_unknown");
    }
    PinterestAccountsManager.getInstance().addAccount(token, user);
    navigator.backAndShowAlert(
        Lang.tr("pinterest.login_success", user), AlertType.CONFIRMATION);
  }
}
